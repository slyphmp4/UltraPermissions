#!/usr/bin/env python3
"""Run the pinned Paper, Folia or Cardboard compatibility probe in a disposable Docker container."""
import argparse
import hashlib
import json
import os
import re
from pathlib import Path
import shutil
import subprocess
import sys
import time
import urllib.request
import uuid
import zipfile

CONFIG = Path(__file__).resolve().parent.parent / "config"


def targets_for(platform):
    return json.loads((CONFIG / f"{platform.lower()}-targets.json").read_text(encoding="utf8"))


def matches_server(result, platform, version, java):
    match = re.match(r"^(\d+\.\d+(?:\.\d+)?)(?=[.-]|$)", result.get("server", ""))
    return (match is not None and match.group(1) == version
            and result.get("platform", "Paper") == platform
            and result.get("java", "").split(".")[0] == str(java))


def command(*args, timeout=180, capture=False):
    return subprocess.run(args, check=True, timeout=timeout, text=True,
                          stdout=subprocess.PIPE if capture else None).stdout


def verified_download(source, destination):
    request = urllib.request.Request(source["url"], headers={
        "User-Agent": "UltraPermissions-tests/5.6.22 (https://github.com/slyphmp4/UltraPermissions)"})
    with urllib.request.urlopen(request, timeout=90) as response:
        data = response.read()
    if hashlib.sha256(data).hexdigest() != source["sha256"]:
        raise RuntimeError(f"{destination.name} SHA-256 mismatch")
    destination.write_bytes(data)


def prepare_cardboard(work, target, version, base, image):
    mods = work / "mods"
    mods.mkdir()
    verified_download(target, mods / "Cardboard.jar")
    verified_download(target["fabric_api"], mods / "fabric-api.jar")
    verified_download(target["installer"], work / "fabric-installer.jar")
    verified_download(target["minecraft"], work / "server.jar")
    launch = ["docker", "run", "--rm", *base, image, "java"]
    command(*launch, "-jar", "fabric-installer.jar", "server", "-mcversion", version, "-loader", target["loader"])
    # Cache the bridge's own libraries before installing either plugin. The bootstrap
    # stops at settings initialization. All gameplay runs below with --network none.
    server = "fabric-server-launch.jar"
    command(*launch, "-Xmx1536M", "-jar", server, "--initSettings", timeout=300)
    return server


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--platform", choices=("Paper", "Folia", "Cardboard"), default="Paper")
    parser.add_argument("--server-version", "--paper-version", dest="version",
                        help="Pinned server version for this platform")
    parser.add_argument("--plugin", type=Path, required=True)
    parser.add_argument("--probe", type=Path, required=True)
    parser.add_argument("--work-dir", type=Path, required=True)
    parser.add_argument("--report-dir", type=Path, required=True)
    parser.add_argument("--accept-eula", action="store_true", help="Accept https://aka.ms/MinecraftEULA for this test server")
    parser.add_argument("--performance", action="store_true", help="One-boot, real-Paper synthetic permission and storage stress test")
    args = parser.parse_args()
    if not args.accept_eula:
        parser.error("This runtime test requires explicit --accept-eula.")
    platform = args.platform
    folia = platform == "Folia"
    args.version = args.version or ("26.3" if folia else "26.4.1")
    targets = targets_for(platform)
    if args.version not in targets:
        parser.error(f"{platform} {args.version} is not pinned.")
    if platform != "Paper" and args.performance:
        parser.error("The synthetic performance workload is defined for Paper.")
    target = targets[args.version]
    connected = not args.performance and (folia or target.get("connected_players", False))
    image, server_sha = target["container_image"], target["sha256"]
    target_name = platform.lower()
    server_jar = target_name + ".jar"
    pinned = {
        "server_platform": platform,
        f"{target_name}_version": args.version,
        f"{target_name}_build": target["build"],
        f"{target_name}_sha256": server_sha,
        "java_major": target["java"],
        "container_image": image,
    }
    if "channel" in target:
        pinned["server_channel"] = target["channel"]
    plugin, probe = args.plugin.resolve(strict=True), args.probe.resolve(strict=True)
    work, reports = args.work_dir.resolve(), args.report_dir.resolve()
    work.mkdir(parents=True, exist_ok=False)
    reports.mkdir(parents=True, exist_ok=True)
    print(f"Downloading pinned {platform} {args.version} build {target['build']} / Java {target['java']}...", flush=True)
    command("docker", "pull", image)
    base = ["--hostname", "localhost", "--memory", "2300m", "--cpus", "2",
            "--pids-limit", "256", "--cap-drop", "ALL", "--security-opt", "no-new-privileges",
            "--mount", f"type=bind,src={work},dst=/data", "--workdir", "/data"]
    if os.name != "nt":
        # Match the bind-mount owner; a root container with dropped capabilities cannot write runner-owned directories.
        base += ["--user", f"{os.getuid()}:{os.getgid()}"]
    # Only the verified server bootstrap can access the network. The plugin is installed afterwards.
    print("Preparing server dependencies (no plugin installed)...", flush=True)
    if platform == "Cardboard":
        server_jar = prepare_cardboard(work, target, args.version, base, image)
        pinned.update(fabric_loader=target["loader"], fabric_api=target["fabric_api"]["version"],
                      fabric_api_sha256=target["fabric_api"]["sha256"], minecraft_sha256=target["minecraft"]["sha256"])
    else:
        verified_download(target, work / server_jar)
        command("docker", "run", "--rm", *base, image, "java", "-Dpaperclip.patchonly=true", "-jar", server_jar)
    (work / "plugins").mkdir(exist_ok=True)
    shutil.copyfile(plugin, work / "plugins/UltraPermissions.jar")
    shutil.copyfile(probe, work / "plugins/RuntimeProbe.jar")
    (work / "eula.txt").write_bytes(b"eula=true\n")
    (work / "server.properties").write_bytes(
        b"online-mode=false\nserver-ip=127.0.0.1\nserver-port=25565\nenable-rcon=false\nenable-query=false\n"
        b"view-distance=2\nsimulation-distance=2\ngenerate-structures=false\nmax-tick-time=60000\n"
        b"level-type=minecraft:flat\ngenerator-settings={\"layers\":[{\"block\":\"minecraft:bedrock\",\"height\":1}],\"biome\":\"minecraft:plains\"}\n"
        b"pause-when-empty-seconds=-1\nenforce-secure-profile=false\nnetwork-compression-threshold=-1\n")
    if connected:
        names = ("FoliaOwnerA", "FoliaOwnerB")
        whitelist = [
            {"uuid": str(uuid.UUID(bytes=hashlib.md5(f"OfflinePlayer:{name}".encode("utf8")).digest(), version=3)), "name": name}
            for name in names
        ]
        (work / "whitelist.json").write_text(json.dumps(whitelist) + "\n", encoding="utf8")
        with (work / "server.properties").open("ab") as properties:
            properties.write(b"white-list=true\nenforce-whitelist=true\n")
    if folia:
        configuration = work / "config"
        configuration.mkdir(exist_ok=True)
        (configuration / "paper-global.yml").write_text("threaded-regions:\n  threads: 2\n", encoding="utf8")

    def run_boot(boot):
        name = "ultrapermissions-probe-" + uuid.uuid4().hex[:12]
        mode = "synthetic performance" if args.performance else f"compatibility boot {boot}/2"
        print(f"Starting {mode} on real {platform} with UltraPermissions; no host ports or network...", flush=True)
        client = None
        client_log = None
        try:
            java_args = ["java", "-Xms512M", "-Xmx1536M"]
            if args.performance:
                java_args.append("-Dultrapermissions.performanceProbe=true")
            if connected:
                java_args.append("-Dultrapermissions.connectedProbe=true")
            java_args.extend(["-jar", server_jar, "--nogui"])
            command("docker", "run", "--detach", "--name", name, "--network", "none", *base, image, *java_args)
            if connected and boot == 1:
                client_log = (reports / f"{target_name}-clients.log").open("w", encoding="utf8")
                client = subprocess.Popen(
                    ["docker", "exec", name, "java", "-Xms16M", "-Xmx96M", "-cp", "plugins/RuntimeProbe.jar",
                     "me.techscode.compatibility.OfflineProbeClient"],
                    stdout=client_log, stderr=subprocess.STDOUT)
            deadline = time.monotonic() + (260 if args.performance else 180 if connected else 150)
            while time.monotonic() < deadline:
                state = json.loads(command("docker", "inspect", "--format", "{{json .State}}", name, capture=True))
                if not state["Running"]:
                    if state["ExitCode"] != 0 or state["OOMKilled"]:
                        raise RuntimeError(f"Boot {boot}: {platform} exited unsuccessfully: {state}")
                    break
                if client is not None and client.poll() not in (None, 0):
                    raise RuntimeError(f"{platform} loopback client exited with status {client.returncode}")
                time.sleep(2)
            else:
                raise TimeoutError(f"Boot {boot}: runtime probe exceeded its deadline")
            result_path = work / "plugins/RuntimeProbe" / ("performance.json" if args.performance else "verification.json")
            result = json.loads(result_path.read_text(encoding="utf8"))
            output_name = "performance-verification.json" if args.performance else f"boot-{boot}-verification.json"
            (reports / output_name).write_text(json.dumps(result, indent=2) + "\n", encoding="utf8")
            if args.performance:
                if (result.get("status") != "passed" or result.get("synthetic_profiles") != 512
                        or result.get("measured_permission_checks", 0) < 400000
                        or result.get("connected_players") != 0
                        or not matches_server(result, platform, args.version, target["java"])):
                    raise RuntimeError(f"Paper performance test failed: {result}")
            else:
                min_checks = 15 if boot == 1 else 10
                if (result.get("status") != "passed" or result.get("boot") != boot
                        or result.get("assertions", 0) < min_checks
                        or not matches_server(result, platform, args.version, target["java"])):
                    raise RuntimeError(f"Boot {boot} failed or did not run expected checks: {result}")
            if connected and boot == 1 and result.get("connected_player_test") is not True:
                raise RuntimeError(f"{platform} did not complete both live client checks")
            if folia and boot == 1 and result.get("distinct_player_regions") is not True:
                raise RuntimeError("Folia probe did not complete live checks in distinct player regions")
            if platform == "Cardboard":
                logs = subprocess.run(["docker", "logs", name], capture_output=True, text=True, check=True)
                for marker in (f"Loading Minecraft {args.version} with Fabric Loader {target['loader']}",
                               f"fabric-api {target['fabric_api']['version']}", f"Cardboard version {target['build']}"):
                    if marker not in logs.stdout + logs.stderr:
                        raise RuntimeError(f"Missing Cardboard runtime marker: {marker}")
            return result
        finally:
            logs = subprocess.run(["docker", "logs", name], capture_output=True, text=True)
            (reports / f"server-boot-{boot}.log").write_text(logs.stdout + logs.stderr, encoding="utf8")
            if sys.exc_info()[0] is not None:
                print(logs.stdout + logs.stderr, flush=True)
            subprocess.run(["docker", "rm", "--force", name], check=False, stdout=subprocess.DEVNULL)
            if client is not None:
                try:
                    client.wait(timeout=5)
                except subprocess.TimeoutExpired:
                    client.kill()
                    client.wait()
            if client_log is not None:
                client_log.close()
                if sys.exc_info()[0] is not None:
                    log = (reports / f"{target_name}-clients.log").read_text(encoding="utf8", errors="replace")
                    print(f"{platform} loopback client diagnostics:\n" + log, flush=True)

    first = run_boot(1)
    if args.performance:
        summary = {
            **first,
            **pinned,
            "plugin_sha256": hashlib.sha256(plugin.read_bytes()).hexdigest(),
            "network": "none",
            "container_cpu_limit": 2,
            "container_memory_limit_mib": 2300,
        }
        (reports / "verification.json").write_text(json.dumps(summary, indent=2) + "\n", encoding="utf8")
        print(json.dumps(summary, indent=2), flush=True)
        return
    if not (work / "plugins/RuntimeProbe/phase-one.marker").exists():
        raise RuntimeError("Boot 1 did not leave an authenticated completion marker")
    # Verify the server actually applies an update staged under the *installed* JAR
    # name. This is a controlled binary fixture, not a GitHub network test.
    staged = work / "plugins/update/UltraPermissions.jar"
    staged.parent.mkdir(exist_ok=True)
    shutil.copyfile(plugin, staged)
    with zipfile.ZipFile(staged, "a") as archive:
        archive.writestr("updater-handover-test.marker", "staged-between-boots\n")
    second = run_boot(2)
    installed = work / "plugins/UltraPermissions.jar"
    with zipfile.ZipFile(installed) as archive:
        if archive.read("updater-handover-test.marker") != b"staged-between-boots\n":
            raise RuntimeError(f"{platform} did not replace the installed JAR from plugins/update on restart")
    if staged.exists():
        raise RuntimeError(f"{platform} left a staged plugin update after successful restart")
    # A configured but unusable database must stop the server, without loading
    # old local rights or damaging the existing authoritative data files.
    permission_folder = work / "plugins/UltraPermissions"
    def permission_files():
        return {p.name: hashlib.sha256(p.read_bytes()).hexdigest()
                for p in permission_folder.glob("*.json") if p.name != "Registry.json"}

    before = permission_files()
    if not {"Users.json", "Permissions.json", "Groups.json", "GroupPaths.json"}.issubset(before):
        raise RuntimeError("Missing permission files before storage failure")
    (permission_folder / "mysql.properties").write_text(
        "hostname=db.invalid\nport=3306\ndatabase=fixture\nusername=fixture\npassword=fixture\nssl=false\n", encoding="utf8")
    name = "ultrapermissions-failclosed-" + uuid.uuid4().hex[:12]
    print(f"Verifying configured-storage startup failure on real {platform}...", flush=True)
    try:
        command("docker", "run", "--detach", "--name", name, "--network", "none", *base, image,
                "java", "-Xms512M", "-Xmx1536M", "-jar", server_jar, "--nogui")
        deadline = time.monotonic() + 150
        while time.monotonic() < deadline:
            state = json.loads(command("docker", "inspect", "--format", "{{json .State}}", name, capture=True))
            if not state["Running"]:
                break
            time.sleep(2)
        else:
            raise TimeoutError(f"Configured MySQL failure did not stop {platform}")
        logs = subprocess.run(["docker", "logs", name], capture_output=True, text=True)
        output = logs.stdout + logs.stderr
        (reports / "server-storage-failure.log").write_text(output, encoding="utf8")
        if "Stopping the server to prevent startup with missing or stale rights" not in output:
            raise RuntimeError("Startup failure did not invoke the permissions safety stop")
        if "[UltraPermissions] Successfully loaded" in output or state["OOMKilled"]:
            raise RuntimeError("Configured MySQL failure loaded the plugin or exhausted memory")
        after = permission_files()
        if before != after:
            raise RuntimeError("Failed MySQL startup changed the existing local permission data")
    finally:
        subprocess.run(["docker", "rm", "--force", name], check=False, stdout=subprocess.DEVNULL)
    result = {
        "status": "passed",
        "assertions": first["assertions"] + second["assertions"] + 3,
        "boots": 3,
        "boot_assertions": [first["assertions"], second["assertions"], 3],
        "server": first["server"],
        "java": second["java"],
        **pinned,
        "plugin_sha256": hashlib.sha256(plugin.read_bytes()).hexdigest(),
        "network": "none",
        "connected_player_test": first["connected_player_test"],
        "distinct_player_regions": first.get("distinct_player_regions", False),
        "persistence_across_restart": True,
        "native_update_folder_handover": True,
        "configured_mysql_failure_stops_server": True,
        "local_rights_unchanged_on_storage_failure": True,
    }
    (reports / "verification.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf8")
    print(json.dumps(result, indent=2), flush=True)


if __name__ == "__main__":
    main()
