[English](README.md) · [Українська](README.uk.md) · [Русский](README.ru.md)

<p align="center"><img src="assets/cover.png" alt="UltraPermissions" width="920"></p>

<p align="center">
<a href="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml"><img src="https://github.com/slyphmp4/UltraPermissions/actions/workflows/ci.yml/badge.svg" alt="Збирання та перевірка"></a>
<a href="https://github.com/slyphmp4/UltraPermissions/releases"><img src="https://img.shields.io/github/v/release/slyphmp4/UltraPermissions" alt="Випуск"></a>
<img src="https://img.shields.io/badge/Minecraft-up%20to%2026.4.1-268c84" alt="Minecraft 26.4.1">
<img src="https://img.shields.io/badge/build-JDK%2021-268c84" alt="JDK 21">
</p>

# UltraPermissions

Керуйте правами, групами й рангами в Minecraft за допомогою команд та оригінального графічного редактора TechsCode. У **[UltraPermissions 5.6.22](docs/releases/5.6.22.uk.md)** додано підтримку Minecraft 26.4.1, виправлено успадкування прав з обмеженнями за світом і сервером та усунено перезапис нових записів під час одночасної роботи зі спільною базою.

**Для Minecraft 26.4.1 потрібна Java 25.** У [таблиці сумісності](docs/COMPATIBILITY.uk.md) наведено перевірені версії Paper, Cardboard і Folia, а також окремі тести Spigot та BungeeCord. Перш ніж встановлювати Paper № 94 (BETA) на робочий сервер, перевірте збірку на його копії.

## Можливості

- Індивідуальні права та групи: дозволи, заборони `-permission.node`, шаблони прав і успадкування.
- Кілька груп у гравця, пріоритети, тимчасове надання груп і прав, автоматичне завершення строку дії.
- Області дії за світом і сервером, зокрема окремі права для BungeeCord.
- Графічні редактори користувачів, груп, прав і ланцюжків рангів, піктограми та налаштування відображення.
- Префікси, суфікси, кольори, основний/додатковий ранг і таймери рангів.
- Підвищення та пониження за налаштовуваними Group Paths.
- Делеговане надання дозволених груп з обмеженням строку дії.
- Локальне JSON-сховище або MySQL, синхронізація з підписом між довіреними вузлами.
- Інтеграції з Vault, PlaceholderAPI, MVdWPlaceholderAPI та NametagEdit.
- Перенесення з LuckPerms/PermissionsEx, копіювання груп, перенесення облікових записів і сховищ File/MySQL.
- Вбудовані офлайн-переклади російською та українською (по 852 рядків інтерфейсу й 159 назв сутностей), довідкова база вузлів прав і журнал перевірок прав.

## Завантаження та встановлення

1. Завантажте **UltraPermissions.jar** з [розділу випусків](https://github.com/slyphmp4/UltraPermissions/releases). JAR із вихідним кодом та ZIP із проєктом Gradle призначені для розробників.
2. Зупиніть сервер і створіть резервну копію теки UltraPermissions та спільної бази даних, якщо вона використовується. Залиште в `plugins` одну копію JAR плагіна й запустіть сервер.
3. Коли гравець приєднається до сервера, виконайте `upc AddSuperAdmin ВашНік` **у консолі**. Після цього гравець зможе відкрити `/uperms`.
4. У мережі оновіть усі вузли одночасно. Перед запуском звірте [налаштування MySQL і проксі](docs/CONFIGURATION.uk.md).

## Команди та права

Основні команди: `/uperms`, `/upc`, `/promote`, `/demote`.

- [Повний список команд і приклади](docs/COMMANDS.uk.md)
- [Модель доступу та вузли прав](docs/PERMISSIONS.uk.md)
- [PlaceholderAPI та інтеграції](docs/PLACEHOLDERS.uk.md)
- [Зміни безпеки й обмеження](docs/SECURITY-CHANGES.uk.md)

## Збирання в IntelliJ IDEA

Відкрийте папку як Gradle-проєкт, виберіть **Gradle Wrapper** і **JDK 21** для Gradle JVM.

```powershell
.\gradlew.bat clean build --offline
```

Linux/macOS:

```sh
bash ./gradlew clean build --offline
```

Під час першого запуску Wrapper завантажує Gradle 9.9.4 з перевіркою SHA-256. Залежності плагіна зафіксовано в `libs`; після завантаження дистрибутива Wrapper збирання не потребує зовнішнього Maven-репозиторію. Готові JAR містяться в `build/libs`.

## CI та перевірка компонентів

GitHub Actions виконує чисте збирання на **Ubuntu і Windows / JDK 21**. `verifyComponents` перевіряє хеші залежностей, склад JAR, відсутність серверних API й тестових класів у плагіні, ресурси, версію, цільовий рівень Java та **7085 контрактів API**. `verifySecurityFixes` перевіряє підроблення й повторне надсилання повідомлень, зв'язування параметрів SQL, відмову пулу, сеанси GUI, кодеки предметів, політику TLS та адміністративні гілки команд. Мережеві з'єднання й запуск системних процесів у тестовій JVM заблоковано.

CI запускає один JAR на восьми версіях Paper, двох збірках Fabric із Cardboard та Folia 26.3. Два локальні клієнти перевіряють меню, введення в чаті й права на Paper і Cardboard для 26.4 та 26.4.1, а також у різних регіонах Folia. Тестові контейнери працюють без доступу до зовнішньої мережі. За тегом `v<version>` після успішних перевірок CI публікує JAR, вихідний код, проєкт Gradle, звіти про сумісність і контрольні суми SHA-256.

## Авторство та ліцензії

UltraPermissions — TechsCode; оригінальні відомості про автора збережено. Підготовка та супровід цієї збірки спільноти з виправленнями безпеки — **slyphmp4**. Ліцензія репозиторію: [GPL-3.0](LICENSE). Сторонні компоненти зберігають власні ліцензії; див. [THIRD-PARTY.md](THIRD-PARTY.uk.md) та `META-INF` у дистрибутиві.
