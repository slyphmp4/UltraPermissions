[English](COMPATIBILITY.md) · [Українська](COMPATIBILITY.uk.md) · [Русский](COMPATIBILITY.ru.md)

# Сумісність із Minecraft до 26.4.1

**Для запуску Minecraft 26.4.1 потрібна Java 25.** UltraPermissions 5.6.22 збирається за допомогою Gradle 9.9.4 та JDK 21 із використанням Spigot API 26.4.1. Класи плагіна розраховані на Java 17. Параметр `api-version: 1.13` зберігає базовий рівень Bukkit API. Сам сервер може вимагати новішої версії Java.

## Перевірки в GitHub Actions

| Сервер Minecraft | Збірка | Java |
|---|---|---|
| Paper 1.20.1 | 196 | 17 |
| Paper 1.20.6 | 151 | 21 |
| Paper 1.21.11 | 132 | 21 |
| Paper 26.1.2 | 74 | 25 |
| Paper 26.2 | 135 | 25 |
| Paper 26.3 | 253 | 25 |
| Paper 26.4 | 67 (ALPHA) | 25 |
| Paper 26.4.1 | [94 (BETA)](https://fill.papermc.io/v3/projects/paper/versions/26.4.1/builds/94) | 25 |
| Fabric 26.4 | [Cardboard 26.4.3](https://github.com/slyphmp4/Cardboard/releases/tag/v26.4.3) · Fabric API 0.169.4+26.4 | 25 |
| Fabric 26.4.1 | [Cardboard 26.4.4](https://github.com/slyphmp4/Cardboard/releases/tag/v26.4.4) · Fabric API 0.170.1+26.4.1 | 25 |
| Folia 26.3 | 28 | 25 |

Обидві збірки Fabric використовують Loader 0.20.1. Для 26.4.1 файл `Cardboard-26.4.1.0.jar` відповідає версії Cardboard **26.4.4**. У матриці для Paper 26.4 та 26.4.1 закріплено попередні збірки. Перед оновленням перевірте меню й сумісність зі своїми плагінами на тестовому сервері. Для Folia перевірено лише версію 26.3.

Файли з адресами завантаження, контрольними сумами серверів та образів Java — [paper-targets.json](../config/paper-targets.json) · [cardboard-targets.json](../config/cardboard-targets.json) · [folia-targets.json](../config/folia-targets.json).

- Усі 11 звітів мають стосуватися одного JAR плагіна. Під час першого запуску перевіряються дозволи, заборони, успадкування, ранги, профілі голів і переклади меню. Під час другого — збереження даних і встановлення оновлення з `plugins/update`. Під час третього перевіряється, що за недоступності налаштованої бази MySQL сервер зупиняється, а локальні файли прав залишаються без змін.
- Два локальні клієнти перевіряють меню, введення в чаті й права на Paper і Fabric із Cardboard для версій 26.4 та 26.4.1. На Folia клієнти входять у різні регіони. Тест перевіряє, що одночасно надані права отримують унікальні номери та зберігаються після перезапуску.
- На Paper 26.2, 26.3, 26.4 та 26.4.1 додатково проводиться навантажувальний тест із 512 синтетичними профілями й щонайменше 400 000 виміряних перевірок прав. Ці профілі не підключаються до сервера.

До випуску додаються `runtime-verification.json` для Paper 26.4.1 і `compatibility-verification.json` для всієї матриці CI.

## Окремі локальні перевірки й обмеження

- [Spigot 26.4.1](https://hub.spigotmc.org/versions/26.4.1.json) № 4682 пройшов усі три запуски на Java 25. Під час першого запуску приєдналися два клієнти. Контрольна сума SHA-256 сервера, зібраного локально за допомогою BuildTools 203, збіглася з опублікованою.
- [BungeeCord b2122](https://github.com/SpigotMC/BungeeCord/releases/tag/build%2Fb2122) перевірено на Java 25 із Paper 26.4.1, двома клієнтами, MariaDB 11.8.10 і MySQL Connector/J 26.7.0. Тест охоплює прив’язку прав до сервера, надання й відкликання прав між вузлами та створення записів до входу гравців. Для проксі потрібен окремий драйвер JDBC. Див. [налаштування мережі](CONFIGURATION.uk.md).
- Окремої перевірки потребують з’єднання з віддаленою MySQL через TLS, відображення в клієнті, повні збірки модів, ланцюжки проксі та частина додаткових інтеграцій. Старі версії Bukkit, Spigot і Paper перевірено вибірково. Velocity не підтримується. Для Fabric потрібен шар сумісності з Bukkit.

## Як повторити перевірку CI

Спочатку зберіть проєкт. Для запуску потрібні Docker і нова робоча тека для кожного тесту. Використовуйте прапорець `--accept-eula`, лише якщо приймаєте [Minecraft EULA](https://aka.ms/MinecraftEULA) для тимчасового сервера.

```sh
python tools/verify_paper.py --platform Paper --server-version 26.4.1 --plugin build/libs/UltraPermissions.jar --probe build/runtime-test/RuntimeProbe.jar --work-dir build/paper-runtime-26.4.1 --report-dir build/reports/runtime --accept-eula
```

Для інших платформ вкажіть `--platform Cardboard --server-version 26.4.1` або `--platform Folia --server-version 26.3`. Завантажувач отримує залежності до встановлення плагіна. Тестовий контейнер працює без зовнішньої мережі й відкритих на хості портів.

[Вимоги Paper](https://docs.papermc.io/paper/getting-started/#requirements)
