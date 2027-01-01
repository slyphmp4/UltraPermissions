[English](THIRD-PARTY.md) · [Українська](THIRD-PARTY.uk.md) · [Русский](THIRD-PARTY.ru.md)

# Сторонні компоненти в UltraPermissions 5.6.22

Автор UltraPermissions — TechsCode. Цю збірку підтримує slyphmp4. На код проєкту поширюється [ліцензія репозиторію](LICENSE). Сторонні компоненти зберігають власні ліцензії.

## Що входить до JAR плагіна

У [маніфесті бібліотек](config/runtime-components.json) зафіксовано 14 вихідних артефактів, їхні контрольні суми SHA-256 та правила перейменування пакетів. Обидва JAR-файли `runtime-libraries` побайтово ідентичні. Компілятор використовує варіант `compile-api`. До JAR плагіна Gradle включає одну копію бібліотек та класи, зібрані з `src/main/java`.

| Group:artifact | Версія | Відомості про ліцензію |
|---|---|---|
| `com.google.code.gson:gson` | 2.15.0 | Apache-2.0 |
| `com.google.errorprone:error_prone_annotations` | 2.54.0 | Apache-2.0 |
| `com.zaxxer:HikariCP` | 7.1.0 | Apache-2.0 |
| `commons-codec:commons-codec` | 1.23.0 | Apache-2.0 |
| `commons-io:commons-io` | 2.22.0 | Apache-2.0 |
| `org.apache.commons:commons-lang3` | 3.22.0 | Apache-2.0 |
| `org.slf4j:slf4j-api` | 2.0.20 | MIT |
| `org.slf4j:slf4j-nop` | 2.0.20 | MIT |
| `org.bstats:bstats-base` | 3.2.1 | Див. дистрибутив компонента |
| `org.bstats:bstats-bukkit` | 3.2.1 | Див. дистрибутив компонента |
| `org.bstats:bstats-bungeecord` | 3.2.1 | Див. дистрибутив компонента |
| `de.tr7zw:item-nbt-api` | 2.16.2 | Див. дистрибутив компонента |
| `org.apache.httpcomponents:httpclient` | 4.5.14 | Apache-2.0 |
| `org.apache.httpcomponents:httpcore` | 4.4.16 | Apache-2.0 |

- **Сумісність HTTP API.** Збережено 84 класи Apache HTTP, зокрема базовий клас публічного [HttpGetWithBody](src/main/java/me/TechsCode/UltraPermissions/base/update/customRequests/HttpGetWithBody.java), типи тіла запиту та допоміжні типи. Оновлення завантажує `java.net.http.HttpClient`. Зі збірки вилучено мережевий клієнт Apache, Commons Logging, анотації JetBrains без версії та метадані пакетів Kyori.
- **Метрики.** Класи bStats усередині NBT API походять із тих самих вихідних артефактів версії 3.2.1, що й у головному плагіні.
- **Ліцензії.** Див. [ліцензії та файли NOTICE](src/main/resources/META-INF/component-licenses) і [метадані Maven](src/main/resources/META-INF/maven). Якщо вбудовані метадані не містять умов ліцензії, перед розповсюдженням перевірте їх у дистрибутиві компонента.

## API для компіляції та додаткові плагіни

[Контрольні суми](config/dependencies.sha256) охоплюють 19 JAR-файлів у `libs`, зокрема два варіанти `runtime-libraries` і 17 [залежностей для компіляції та тестів](libs/compile-only/provenance.json). Останні виключено з `UltraPermissions.jar`.

Під час збирання використовуються Spigot API 26.4.1, BungeeCord 1.21-R0.4, Vault 1.7.3, PlaceholderAPI 2.12.3, MVdWPlaceholderAPI 3.1.1, LuckPerms API 5.5, PermissionsEx 1.23.4, Guava 33.8.0-jre, Authlib 10.0.77, JetBrains annotations 26.1.0, JSR-305 3.0.2 і Lombok 1.18.48. Для компіляції вибрано версію Authlib, у якій API `GameProfile` сумісний із Java 17. Під час запуску використовується версія Authlib, яку постачає сервер. Якщо встановлено [NametagEdit](src/main/java/me/TechsCode/UltraPermissions/hooks/pluginHooks/NametagEditHook.java), UltraPermissions знаходить його публічні методи під час роботи.

Перевіряйте версії бібліотек сервера, проксі, інших плагінів та драйвера JDBC окремо. Контрольні суми підтверджують цілісність файлів. Докладніше про [перевірки збірки й оновлення залежностей](docs/build-integrity.md).
