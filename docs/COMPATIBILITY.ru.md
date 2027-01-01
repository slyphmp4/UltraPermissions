[English](COMPATIBILITY.md) · [Українська](COMPATIBILITY.uk.md) · [Русский](COMPATIBILITY.ru.md)

# Совместимость с Minecraft до 26.4.1

**Для запуска Minecraft 26.4.1 нужна Java 25.** UltraPermissions 5.6.22 собирается с помощью Gradle 9.9.4 и JDK 21 с использованием Spigot API 26.4.1. Классы плагина рассчитаны на Java 17. Параметр `api-version: 1.13` сохраняет базовый уровень Bukkit API. Сам сервер может требовать более новую версию Java.

## Проверки в GitHub Actions

| Сервер Minecraft | Сборка | Java |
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

Обе сборки Fabric используют Loader 0.20.1. Для 26.4.1 файл `Cardboard-26.4.1.0.jar` соответствует версии Cardboard **26.4.4**. В матрице для Paper 26.4 и 26.4.1 закреплены предварительные сборки. Перед обновлением проверьте меню и совместимость со своими плагинами на тестовом сервере. Для Folia проверена только версия 26.3.

Файлы с адресами загрузки, контрольными суммами серверов и образов Java — [paper-targets.json](../config/paper-targets.json) · [cardboard-targets.json](../config/cardboard-targets.json) · [folia-targets.json](../config/folia-targets.json).

- Все 11 отчётов должны относиться к одному JAR плагина. При первом запуске проверяются разрешения, запреты, наследование, ранги, профили голов и переводы меню. При втором — сохранность данных и установка обновления из `plugins/update`. При третьем проверяется, что при недоступности настроенной базы MySQL сервер останавливается, а локальные файлы прав остаются без изменений.
- Два локальных клиента проверяют меню, ввод в чате и права на Paper и Fabric с Cardboard для версий 26.4 и 26.4.1. На Folia клиенты входят в разные регионы. Тест проверяет, что выданные одновременно права получают уникальные номера и сохраняются после перезапуска.
- На Paper 26.2, 26.3, 26.4 и 26.4.1 дополнительно проводится нагрузочный тест с 512 синтетическими профилями и минимум 400 000 измеренных проверок прав. Эти профили не подключаются к серверу.

К выпуску прилагаются `runtime-verification.json` для Paper 26.4.1 и `compatibility-verification.json` для всей матрицы CI.

## Отдельные локальные проверки и ограничения

- [Spigot 26.4.1](https://hub.spigotmc.org/versions/26.4.1.json) № 4682 прошёл все три запуска на Java 25. При первом запуске подключились два клиента. Контрольная сумма SHA-256 сервера, собранного локально с помощью BuildTools 203, совпала с опубликованной.
- [BungeeCord b2122](https://github.com/SpigotMC/BungeeCord/releases/tag/build%2Fb2122) проверен на Java 25 с Paper 26.4.1, двумя клиентами, MariaDB 11.8.10 и MySQL Connector/J 26.7.0. Тест охватывает привязку прав к серверу, выдачу и отзыв прав между узлами и создание записей до входа игроков. Прокси нужен отдельный драйвер JDBC. См. [настройку сети](CONFIGURATION.ru.md).
- Отдельной проверки требуют подключение к удалённой MySQL по TLS, отрисовка на клиенте, полные сборки модов, цепочки прокси и часть дополнительных интеграций. Старые версии Bukkit, Spigot и Paper проверены выборочно. Velocity не поддерживается. Для Fabric нужен слой совместимости с Bukkit.

## Как повторить проверку CI

Сначала соберите проект. Для запуска нужны Docker и новая рабочая папка для каждого теста. Используйте флаг `--accept-eula`, только если принимаете [Minecraft EULA](https://aka.ms/MinecraftEULA) для временного сервера.

```sh
python tools/verify_paper.py --platform Paper --server-version 26.4.1 --plugin build/libs/UltraPermissions.jar --probe build/runtime-test/RuntimeProbe.jar --work-dir build/paper-runtime-26.4.1 --report-dir build/reports/runtime --accept-eula
```

Для других платформ укажите `--platform Cardboard --server-version 26.4.1` или `--platform Folia --server-version 26.3`. Загрузчик скачивает зависимости до установки плагина. Тестовый контейнер работает без внешней сети и открытых на хосте портов.

[Требования Paper](https://docs.papermc.io/paper/getting-started/#requirements)
