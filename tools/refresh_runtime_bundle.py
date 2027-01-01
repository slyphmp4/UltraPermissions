#!/usr/bin/env python3
"""Explicit maintenance operation: rebuild the pinned, relocated runtime bundle.

Normal Gradle builds never download dependencies or run this script. Inputs are
locked by SHA-256 in config/runtime-components.json. Java class constant-pool
UTF8 entries are relocated without changing executable instructions/indices.
"""
import argparse
import hashlib
import io
import json
from pathlib import Path
import re
import struct
import urllib.request
import zipfile

ROOT = Path(__file__).resolve().parents[1]
PREFIX = "me/TechsCode/UltraPermissions/dependencies/"


def http_request_api(classes):
    """Keep the original HttpGetWithBody superclass and entity API, without a network client."""
    roots = ("client/methods/HttpEntityEnclosingRequestBase", "entity/StringEntity",
             "entity/ByteArrayEntity", "entity/BasicHttpEntity", "util/EntityUtils")
    pending = ["org/apache/http/" + name + ".class" for name in roots]
    keep = {}
    while pending:
        name = pending.pop()
        if name in keep:
            continue
        data = keep[name] = classes[name]
        # Descriptors, interfaces, signatures, nested types and class literals.
        for ref in re.findall(rb"org/apache/http/[\w$/]+", data):
            pending.append(ref.decode("ascii") + ".class")
        if b"org/apache/commons/" in data or (name.startswith("org/apache/http/impl/")
                and name != "org/apache/http/impl/io/EmptyInputStream.class"):
            raise ValueError(f"Unexpected HTTP implementation dependency in {name}")
    return keep


def remap(data, mappings):
    for original, target in sorted(mappings.items(), key=lambda pair: -len(pair[0])):
        data = data.replace(original.encode(), target.encode())
        data = data.replace(original.replace("/", ".").encode(), target.replace("/", ".").encode())
    return data


def relocate_class(data, mappings):
    if data[:4] != b"\xca\xfe\xba\xbe":
        raise ValueError("Not a Java class")
    result = bytearray(data[:10])
    count = struct.unpack_from(">H", data, 8)[0]
    offset, index = 10, 1
    while index < count:
        tag = data[offset]
        result.append(tag)
        offset += 1
        if tag == 1:
            size = struct.unpack_from(">H", data, offset)[0]
            offset += 2
            text = remap(data[offset:offset + size], mappings)
            result += struct.pack(">H", len(text)) + text
            offset += size
        else:
            size = {3: 4, 4: 4, 5: 8, 6: 8, 7: 2, 8: 2, 9: 4, 10: 4,
                    11: 4, 12: 4, 15: 3, 16: 2, 17: 4, 18: 4, 19: 2, 20: 2}[tag]
            result += data[offset:offset + size]
            offset += size
            if tag in (5, 6):
                index += 1
        index += 1
    return bytes(result) + data[offset:]


def read_input(item, cache, download):
    path = cache / item["filename"]
    if not path.is_file():
        if not download:
            raise RuntimeError(f"Missing {path}; use --download for this maintenance operation")
        request = urllib.request.Request(item["url"], headers={"User-Agent": "UltraPermissions-dependency-maintenance"})
        with urllib.request.urlopen(request, timeout=60) as response:
            data = response.read(32 * 1024 * 1024 + 1)
        if len(data) > 32 * 1024 * 1024:
            raise RuntimeError("Dependency exceeds maintenance download limit")
        if hashlib.sha256(data).hexdigest() != item["sha256"]:
            raise RuntimeError(f"Input checksum mismatch: {item['filename']}")
        path.write_bytes(data)
    data = path.read_bytes()
    if hashlib.sha256(data).hexdigest() != item["sha256"]:
        raise RuntimeError(f"Cached input checksum mismatch: {path}")
    if hashlib.new(item["upstream_checksum_algorithm"], data).hexdigest() != item["upstream_checksum"]:
        raise RuntimeError(f"Upstream checksum mismatch: {path}")
    return data


def archive(entries):
    output = io.BytesIO()
    with zipfile.ZipFile(output, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as jar:
        for name, data in sorted(entries.items()):
            entry = zipfile.ZipInfo(name, (1980, 1, 1, 0, 0, 0))
            entry.compress_type = zipfile.ZIP_DEFLATED
            entry.create_system = 3
            entry.external_attr = 0o100644 << 16
            jar.writestr(entry, data)
    return output.getvalue()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache-dir", type=Path, default=ROOT / "build/dependency-downloads")
    parser.add_argument("--download", action="store_true")
    parser.add_argument("--check", action="store_true", help="Compare rebuilt classes and resources without writing project files")
    args = parser.parse_args()
    args.cache_dir.mkdir(parents=True, exist_ok=True)
    lock = json.loads((ROOT / "config/runtime-components.json").read_text(encoding="utf-8"))
    components = lock["components"]
    mappings = {item["source_package"]: item["target_package"] for item in components}
    classes, http_classes, generated = {}, {}, {}
    resources = ROOT / "src/main/resources"

    def resource(dest, data):
        if not dest.resolve().is_relative_to(resources.resolve()):
            raise ValueError(f"Resource outside project: {dest}")
        if dest.suffix in (".xml", ".txt", ".properties") or dest.name in ("LICENSE", "NOTICE"):
            data = data.replace(b"\r\n", b"\n")  # match the repository's .gitattributes
            if dest.name == "NOTICE" and dest.parent.name in ("httpclient", "httpcore"):
                data = data.rstrip(b"\n") + b"\n"
        if dest in generated and data != generated[dest]:
            raise ValueError(f"Conflicting resource: {dest}")
        generated[dest] = data

    for item in components:
        with zipfile.ZipFile(io.BytesIO(read_input(item, args.cache_dir, args.download))) as jar:
            for name in jar.namelist():
                if name.endswith("/") or name.startswith("META-INF/versions/") or name == "module-info.class":
                    continue
                data = jar.read(name)
                mapped = remap(name.encode(), mappings).decode()
                if name.endswith(".class"):
                    if not name.startswith(item["source_package"] + "/"):
                        continue
                    if not 45 <= int.from_bytes(data[6:8], "big") <= min(61, item["maximum_base_class_major"]):
                        raise ValueError(f"Unexpected class file version: {name}")
                    if mapped in classes or mapped in http_classes:
                        raise ValueError(f"Duplicate library class: {mapped}")
                    if item["group"] == "org.apache.httpcomponents":
                        http_classes[mapped] = data
                    else:
                        classes[mapped] = relocate_class(data, mappings)
                elif name.startswith("META-INF/maven/"):
                    resource(resources / name, data)
                elif name.startswith("META-INF/services/"):
                    service = remap(name[len("META-INF/services/"):].encode(), mappings).decode()
                    resource(resources / "META-INF/services" / service, remap(data, mappings))
                elif name.startswith("META-INF/") and any(x in name.upper() for x in ("LICENSE", "NOTICE")):
                    resource(resources / "META-INF/component-licenses" / item["artifact"] / Path(name).name, data)
                elif name.startswith(item["source_package"] + "/"):
                    resource(resources / mapped, data)
        properties = resources / "META-INF/maven" / item["group"] / item["artifact"] / "pom.properties"
        if properties not in generated:
            resource(properties, ("groupId={group}\nartifactId={artifact}\nversion={version}\n".format(**item)).encode())
    classes.update(http_request_api(http_classes))
    # The NBT API carries its own relocated bStats facade. Keep both facades on
    # the same pinned version instead of silently shipping a second old copy.
    metric_prefix = PREFIX + "nbt/utils/metrics/"
    classes = {n: data for n, data in classes.items() if not n.startswith(metric_prefix)}
    for item in components:
        if item["artifact"] not in ("bstats-base", "bstats-bukkit"):
            continue
        metric_map = {"org/bstats": metric_prefix.rstrip("/")}
        with zipfile.ZipFile(io.BytesIO(read_input(item, args.cache_dir, args.download))) as jar:
            for name in jar.namelist():
                if name.startswith("org/bstats/") and name.endswith(".class"):
                    classes[remap(name.encode(), metric_map).decode()] = relocate_class(jar.read(name), metric_map)
    bundle = archive(classes)
    folder = ROOT / "libs/repository/me/techscode/ultrapermissions/runtime-libraries" / lock["bundle_version"]
    if not args.check:
        folder.mkdir(parents=True, exist_ok=True)
    for path, data in generated.items():
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                raise ValueError(f"Resource is out of sync: {path}")
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    for suffix in ("", "-compile-api"):
        dest = folder / f"runtime-libraries-{lock['bundle_version']}{suffix}.jar"
        if args.check:
            # Compare uncompressed entries across Python/zlib versions.
            with zipfile.ZipFile(dest) as checked:
                if checked.namelist() != sorted(classes) or any(checked.read(n) != d for n, d in classes.items()):
                    raise ValueError(f"Library classes are out of sync: {dest}")
        else:
            dest.write_bytes(bundle)
    pom = folder / f"runtime-libraries-{lock['bundle_version']}.pom"
    content = (
        '<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>'
        '<groupId>me.techscode.ultrapermissions</groupId><artifactId>runtime-libraries</artifactId>'
        f'<version>{lock["bundle_version"]}</version><description>Pinned relocated runtime libraries</description></project>\n')
    if args.check:
        if pom.read_text(encoding="utf-8") != content:
            raise ValueError(f"Out-of-date Maven metadata: {pom}")
    else:
        pom.write_text(content, encoding="utf-8", newline="\n")
    print(f"Rebuilt {len(classes)} library classes; SHA-256 {hashlib.sha256(bundle).hexdigest()}")


if __name__ == "__main__":
    main()
