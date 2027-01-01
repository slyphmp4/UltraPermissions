[English](README.md) · [Українська](README.uk.md) · [Русский](README.ru.md)

<p align="center"><img src="assets/cover.png" alt="UltraPermissions" width="920"></p>

<p align="center">
<a href="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml"><img src="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml/badge.svg" alt="Сборка и проверка"></a>
<a href="https://github.com/slyphmp4/UltraPermissions/releases"><img src="https://img.shields.io/github/v/release/slyphmp4/UltraPermissions" alt="Релиз"></a>
<img src="https://img.shields.io/badge/Minecraft-up%20to%2026.4.1-268c84" alt="Minecraft 26.4.1">
<img src="https://img.shields.io/badge/build-JDK%2021-268c84" alt="JDK 21">
</p>

# UltraPermissions

Управляйте правами, группами и рангами в Minecraft через команды и оригинальный графический редактор TechsCode. В **[UltraPermissions 5.6.22](docs/releases/5.6.22.ru.md)** добавлена поддержка Minecraft 26.4.1, исправлено наследование прав с ограничениями по миру и серверу и предотвращена перезапись новых записей при одновременной работе с общей базой.

**Для Minecraft 26.4.1 нужна Java 25.** В [таблице совместимости](docs/COMPATIBILITY.ru.md) перечислены проверенные версии Paper, Cardboard и Folia, а также отдельные тесты Spigot и BungeeCord. Прежде чем ставить Paper № 94 (BETA) на рабочий сервер, проверьте сборку на его копии.

## Возможности

- Индивидуальные права и группы: разрешения, запреты `-permission.node`, шаблоны прав и наследование.
- Несколько групп у игрока, приоритеты, временная выдача групп и прав, автоматическое истечение сроков.
- Области действия по миру и серверу; отдельные права для BungeeCord.
- GUI для пользователей, групп, разрешений и цепочек рангов; иконки и настройки отображения.
- Префиксы, суффиксы, цвета, основной/дополнительный ранг и таймеры рангов.
- Повышение/понижение по настраиваемым Group Paths.
- Делегированная выдача разрешённых групп с ограничением времени выдачи.
- Локальное JSON-хранилище или MySQL; подписанная синхронизация между доверенными узлами.
- Интеграции Vault, PlaceholderAPI, MVdWPlaceholderAPI и NametagEdit.
- Перенос данных из LuckPerms/PermissionsEx, копирование групп, перенос аккаунтов и перенос хранилищ File/MySQL.
- Встроенные офлайн-переводы на русский и украинский (по 852 строк интерфейса и 159 названий существ), справочная база узлов прав и журнал проверки прав.

## Скачать и установить

1. Скачайте **UltraPermissions.jar** из [раздела релизов](https://github.com/slyphmp4/UltraPermissions/releases). JAR с исходниками и ZIP с проектом Gradle предназначены для разработчиков.
2. Остановите сервер, сделайте резервную копию папки UltraPermissions и общей базы данных, если она используется. Оставьте в `plugins` одну копию JAR плагина и запустите сервер.
3. Когда игрок войдёт на сервер, выполните `upc AddSuperAdmin ВашНик` **в консоли**. После этого игрок сможет открыть `/uperms`.
4. В сети обновите все узлы одновременно. Перед запуском сверьте [настройки MySQL и прокси](docs/CONFIGURATION.ru.md).

## Команды и права

Основные команды: `/uperms`, `/upc`, `/promote`, `/demote`.

- [Полный список команд и примеры](docs/COMMANDS.ru.md)
- [Модель доступа и узлы прав](docs/PERMISSIONS.ru.md)
- [PlaceholderAPI и интеграции](docs/PLACEHOLDERS.ru.md)
- [Изменения безопасности и ограничения](docs/SECURITY-CHANGES.ru.md)

## Собрать в IntelliJ IDEA

Откройте папку как Gradle-проект, используйте **Gradle Wrapper** и **JDK 21** в Gradle JVM.

```powershell
.\gradlew.bat clean build --offline
```

Linux/macOS:

```sh
bash ./gradlew clean build --offline
```

Первый запуск Wrapper скачивает Gradle 9.9.4 с проверкой SHA-256. Зависимости плагина закреплены в `libs`, после загрузки Wrapper сборка не требует внешнего Maven-репозитория. Готовые JAR находятся в `build/libs`.

## CI и проверка компонентов

GitHub Actions запускает чистую сборку на **Ubuntu и Windows / JDK 21**. `verifyComponents` проверяет SHA зависимостей, состав JAR, отсутствие серверных API и тестовых классов в плагине, ресурсы, версию, целевой уровень Java и **7085 контрактов API**. `verifySecurityFixes` проверяет подделку/повтор сообщений, связывание параметров SQL, отказ пула, сессии GUI, кодеки предметов, политику TLS и административные ветки команд. Сеть и системные процессы в тестовой JVM заблокированы.

CI запускает один JAR на восьми версиях Paper, двух сборках Fabric с Cardboard и Folia 26.3. Два локальных клиента проверяют меню, ввод в чате и права на Paper и Cardboard для 26.4 и 26.4.1, а также в разных регионах Folia. Тестовые контейнеры работают без доступа во внешнюю сеть. По тегу `v<version>` после успешных проверок CI публикует JAR, исходники, проект Gradle, отчёты о совместимости и контрольные суммы SHA-256.

## Авторство и лицензии

UltraPermissions — TechsCode; исходные обозначения автора сохранены. Подготовка и сопровождение этой сборки сообщества с исправлениями безопасности — **slyphmp4**. Лицензия репозитория: [GPL-3.0](LICENSE); сторонние компоненты сохраняют собственные лицензии, см. [THIRD-PARTY.md](THIRD-PARTY.ru.md) и `META-INF` в поставке.
