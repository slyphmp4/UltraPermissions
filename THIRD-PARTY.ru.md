[English](THIRD-PARTY.md) · [Українська](THIRD-PARTY.uk.md) · [Русский](THIRD-PARTY.ru.md)

# Сторонние компоненты в UltraPermissions 5.6.22

Автор UltraPermissions — TechsCode. Эту сборку поддерживает slyphmp4. На код проекта распространяется [лицензия репозитория](LICENSE). У сторонних компонентов свои лицензии.

## Что входит в JAR плагина

В [манифесте библиотек](config/runtime-components.json) зафиксированы 14 исходных артефактов, их контрольные суммы SHA-256 и правила переименования пакетов. Оба JAR-файла `runtime-libraries` побайтно совпадают. Компилятор использует вариант `compile-api`. В JAR плагина Gradle включает одну копию библиотек и классы, собранные из `src/main/java`.

| Group:artifact | Версия | Сведения о лицензии |
|---|---|---|
| `com.google.code.gson:gson` | 2.15.0 | Apache-2.0 |
| `com.google.errorprone:error_prone_annotations` | 2.54.0 | Apache-2.0 |
| `com.zaxxer:HikariCP` | 7.1.0 | Apache-2.0 |
| `commons-codec:commons-codec` | 1.23.0 | Apache-2.0 |
| `commons-io:commons-io` | 2.22.0 | Apache-2.0 |
| `org.apache.commons:commons-lang3` | 3.22.0 | Apache-2.0 |
| `org.slf4j:slf4j-api` | 2.0.20 | MIT |
| `org.slf4j:slf4j-nop` | 2.0.20 | MIT |
| `org.bstats:bstats-base` | 3.2.1 | См. дистрибутив компонента |
| `org.bstats:bstats-bukkit` | 3.2.1 | См. дистрибутив компонента |
| `org.bstats:bstats-bungeecord` | 3.2.1 | См. дистрибутив компонента |
| `de.tr7zw:item-nbt-api` | 2.16.2 | См. дистрибутив компонента |
| `org.apache.httpcomponents:httpclient` | 4.5.14 | Apache-2.0 |
| `org.apache.httpcomponents:httpcore` | 4.4.16 | Apache-2.0 |

- **Совместимость HTTP API.** Сохранены 84 класса Apache HTTP, в том числе базовый класс публичного [HttpGetWithBody](src/main/java/me/TechsCode/UltraPermissions/base/update/customRequests/HttpGetWithBody.java), типы тела запроса и вспомогательные типы. Обновления скачивает `java.net.http.HttpClient`. Из сборки удалены сетевой клиент Apache, Commons Logging, аннотации JetBrains без версии и метаданные пакетов Kyori.
- **Метрики.** Внутри NBT API используется копия классов bStats из тех же исходных артефактов версии 3.2.1, что и в основном плагине.
- **Лицензии.** См. [лицензии и файлы NOTICE](src/main/resources/META-INF/component-licenses) и [метаданные Maven](src/main/resources/META-INF/maven). Если во встроенных метаданных нет условий лицензии, перед распространением проверьте их в дистрибутиве компонента.

## API для компиляции и дополнительные плагины

[Контрольные суммы](config/dependencies.sha256) охватывают 19 JAR-файлов в `libs`, включая два варианта `runtime-libraries` и 17 [зависимостей для компиляции и тестов](libs/compile-only/provenance.json). Последние исключены из `UltraPermissions.jar`.

При сборке используются Spigot API 26.4.1, BungeeCord 1.21-R0.4, Vault 1.7.3, PlaceholderAPI 2.12.3, MVdWPlaceholderAPI 3.1.1, LuckPerms API 5.5, PermissionsEx 1.23.4, Guava 33.8.0-jre, Authlib 10.0.77, JetBrains annotations 26.1.0, JSR-305 3.0.2 и Lombok 1.18.48. Для компиляции выбрана версия Authlib, в которой API `GameProfile` совместим с Java 17. При запуске используется версия Authlib, которую поставляет сервер. Если установлен [NametagEdit](src/main/java/me/TechsCode/UltraPermissions/hooks/pluginHooks/NametagEditHook.java), UltraPermissions находит его публичные методы во время работы.

Проверяйте версии библиотек сервера, прокси, других плагинов и драйвера JDBC отдельно. Контрольные суммы подтверждают целостность файлов. Подробнее о [проверках сборки и обновлении зависимостей](docs/build-integrity.md).
