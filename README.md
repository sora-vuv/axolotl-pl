# Axolotl

Axolotl — язык для JVM с проверкой `null` при компиляции и обработкой ошибок через `Result`.
Компилятор переводит файлы `.axl` в читаемый код Java 21. В одном модуле можно вызывать Java
из Axolotl и функции Axolotl из Java.

## Демонстрация в IntelliJ IDEA

[![Запись работы Axolotl в IntelliJ IDEA, 1 минута 56 секунд](demo/Axolotl-IDEA.webp)](demo/Axolotl-IDEA.mp4)

[Скачать MP4 · 1:56](https://raw.githubusercontent.com/sora-vuv/axolotl-pl/main/demo/Axolotl-IDEA.mp4) · [Исходный код](samples/showcase/src/app/Main.axl) · [Запустить пример](samples/showcase/README.md)

| Время | Что происходит |
|---|---|
| 00:04 | `when` и `is` уточняют тип входных данных в каждой ветке. |
| 00:17 | Компилятор указывает на небезопасный вызов `trim()`. Исправляем ошибку `AXL102` с помощью `?.` и `?:`. |
| 00:50 | Запускаем программу для трёх входных значений и проверяем полученный класс через `javap`. |
| 01:13 | Вызываем функцию из Java, проверяем самосборку компилятора и запускаем программу в IDEA. |

## Быстрый запуск

Axolotl доступен на GitHub в исходном виде. Его библиотеки и плагины не опубликованы
в Maven Central или Gradle Plugin Portal. Для запуска примера достаточно Git и полного
JDK 21. Укажите путь к JDK в `JAVA_HOME`. Если переменная не задана, добавьте каталог
`bin` этого JDK в `PATH`.

Склонируйте проект и перейдите в его каталог. Команды одинаковы для всех систем.

```sh
git clone https://github.com/sora-vuv/axolotl-pl.git
cd axolotl-pl
```

Соберите компилятор и запустите пример из видео. При первом запуске нужен интернет
для загрузки Gradle и сторонних зависимостей. Gradle Wrapper уже есть в репозитории.

**Linux и macOS**

```sh
./gradlew :axl-cli:installDist
./axl-cli/build/install/axl/bin/axl --no-daemon run samples/showcase/src/app/Main.axl
```

**Windows PowerShell**

```powershell
.\gradlew.bat :axl-cli:installDist
.\axl-cli\build\install\axl\bin\axl.bat --no-daemon run samples/showcase/src/app/Main.axl
```

Программа удваивает число из строки `"21"`. Для строки `"oops"` и отсутствующего значения
она возвращает две разные ошибки и завершается с кодом 0.

```text
Ok[value=42]
Err[error=invalid: oops]
Err[error=missing]
```

Чтобы запустить свой файл, замените `samples/showcase/src/app/Main.axl` в команде
`run` на путь к нему.

### Подключение к отдельному проекту

Для примера выше этот шаг можно пропустить. Чтобы использовать Axolotl в другом
проекте, из корня клонированного репозитория установите библиотеки, компилятор
и плагин Gradle в локальный репозиторий Maven (обычно `~/.m2/repository`).

```sh
./gradlew publishToMavenLocal
```

В [проекте Gradle](docs/install.md#gradle) добавьте `mavenLocal()` в репозитории
плагинов и зависимостей. Для [проекта Maven](docs/maven.md) после предыдущей команды
установите также плагин Maven.

```sh
cd axl-maven-plugin
./mvnw install "-Dinvoker.skip=true"
```

В PowerShell используйте `.\gradlew.bat` и `.\mvnw.cmd` вместо `./gradlew` и `./mvnw`.
Готовый пример настройки есть в [pom.xml](samples/maven-app/pom.xml). Для создания
проекта из архетипа [установите архетип отдельно](docs/install.md#maven).

## Как устроен пример

```axl
class Reader(val mode: Mode) {
    fn read(input: Input) -> Result<Int, String> = when (input) {
        is Text -> parse(input.raw(), mode)
        is Missing -> Err(input.label()?.trim() ?: "missing")
    }
}
```

В ветке `is Text` компилятор разрешает вызвать `raw()` без явного приведения типа.
В ветке `is Missing` метод `label()` возвращает `String?`. Если метка равна `null`,
оператор `?.` пропускает вызов `trim()`, а `?:` подставляет строку `"missing"`.

## Документация

| Задача | Материалы |
|---|---|
| Изучить синтаксис | [Обзор](docs/tour.md) · [Справочник языка](docs/language.md) · [Проверки null](docs/null-safety.md) |
| Создать проект | [Первые шаги](docs/getting-started.md) · [Установка](docs/install.md) · [Gradle](docs/gradle.md) · [Maven](docs/maven.md) |
| Настроить редактор | [IntelliJ IDEA](docs/intellij.md) · [VS Code](editors/vscode/README.md) · [Языковой сервер](docs/lsp.md) |
| Разобраться в компиляторе | [Генерация Java](docs/expansion.md) · [Самосборка](docs/self-hosting.md) · [Архитектурные решения](docs/decisions.md) |

[Полная документация](docs/index.md) написана на английском. Для локального просмотра установите
MkDocs командой `pip install mkdocs` и запустите `mkdocs serve` из корня репозитория.

## Проверка сборки

| Команда | Что проверяет |
|---|---|
| `./gradlew check` | Компилятор, CLI, интеграции редакторов, плагины Gradle и Maven и [порты библиотек](corpus/README.md). |
| `./gradlew corpus` | Порты библиотек и приложения, использующие JVM-фреймворки. |
| `./gradlew :axl-cli:verifyBootstrap :axl-cli:compileCompilerSources` | Совпадение сгенерированной Java с сохранённым снимком и сборку ядра из исходников Axolotl и Java. |

## Авторы и лицензия

Автор проекта — Anton Kochergin. Вклад участников отражён
в истории Git и [журнале проверок](docs/audits.md). Проект распространяется по лицензии
[Apache 2.0](LICENSE). Сведения о сторонних компонентах приведены в [NOTICE](NOTICE).
