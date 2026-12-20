# Axolotl

Axolotl — язык для JVM с проверкой `null` при компиляции и обработкой ошибок через `Result`.
Компилятор переводит файлы `.axl` в читаемый код Java 21. В одном модуле можно вызывать Java
из Axolotl и функции Axolotl из Java.

## Демонстрация в IntelliJ IDEA

[![Запись работы Axolotl в IntelliJ IDEA, 1 минута 56 секунд](demo/Axolotl-IDEA.webp)](demo/Axolotl-IDEA.mp4)

[Скачать MP4 · 1:56](https://raw.githubusercontent.com/sora-vuv/axolotl-pl/main/demo/Axolotl-IDEA.mp4) · [Исходный код](samples/showcase/src/app/Main.axl) · [Повторить в IDEA](#как-повторить-демонстрацию-в-intellij-idea) · [Запустить пример](samples/showcase/README.md)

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

## Как повторить демонстрацию в IntelliJ IDEA

В видео используется IntelliJ IDEA Community 2024.2.6 с JDK 21. Плагин поддерживает
Community и Ultimate начиная с 2024.2. Сначала клонируйте репозиторий, как описано
в разделе [«Быстрый запуск»](#быстрый-запуск).

### Сборка и установка плагина

Из корня `axolotl-pl` соберите ZIP плагина и утилиту командной строки Axolotl.
При первой сборке Gradle скачает платформу IntelliJ. Устанавливать Maven или
публиковать библиотеки локально для этого примера не требуется.

**Linux и macOS**

```sh
./gradlew :axl-intellij:buildPlugin :axl-cli:installDist
```

**Windows PowerShell**

```powershell
.\gradlew.bat :axl-intellij:buildPlugin :axl-cli:installDist
```

1. В IDEA откройте **Settings → Plugins → ⚙ → Install Plugin from Disk…**.
2. Выберите `axl-intellij/build/distributions/axl-intellij-0.4.0.zip` без распаковки.
   Перезапустите IDEA, если она предложит это сделать.
3. Проверьте, что в **Plugins → Installed** включён **Axolotl**.
4. Через **File → Open** откройте каталог `samples/showcase` как отдельный проект.
   В **File → Project Structure → Project** выберите **SDK → JDK 21**.
   Если список **Modules** пуст, через **+ → Import Module** выберите каталог
   `samples/showcase` и создайте модуль из существующих исходников.
   В **Modules → Sources** отметьте `src` как **Sources**.
5. Откройте [src/app/Main.axl](samples/showcase/src/app/Main.axl). После индексации
   проверьте подсветку и значок запуска рядом с `fn main()`.

<details>
<summary><strong>Повторить все шаги видео от ошибки AXL102 до кнопки Run</strong></summary>

Во встроенном терминале IDEA из каталога `samples/showcase` добавьте CLI в путь
текущей сессии. Для команд `java` и `javap` в `PATH` нужен также каталог `bin` JDK 21.

```sh
# Linux и macOS
export PATH="$PWD/../../axl-cli/build/install/axl/bin:$PATH"
```

```powershell
# Windows PowerShell
$env:Path = "$PWD\..\..\axl-cli\build\install\axl\bin;$env:Path"
```

**00:17 · Проверка null.** В ветке `is Missing` временно замените
`input.label()?.trim() ?: "missing"` на `input.label().trim()`. Сохраните файл
и выполните `axl --no-daemon check src`. Ожидается ошибка `AXL102` на строке 11.
Верните исходное выражение и сохраните файл.

**00:50 · Запуск и байткод.** Теперь проверка проходит без вывода. Сравните
три строки результата с разделом «Быстрый запуск». После сборки откройте `generated/app/Main.java`
и найдите в выводе `javap` имя исходного файла `Main.axl` и метод `parse`.

```sh
axl --no-daemon check src
axl --no-daemon run src/app/Main.axl
axl --no-daemon build src -s generated -d out
javap -classpath out app.Main
```

**01:13 · Вызов из Java.** Создайте файл `samples/showcase/Caller.java` рядом
с каталогом `src`. Передайте строку `"7"` и проверьте результат `Ok[value=14]`.

```java
import app.Main;

class Caller {
    public static void main(String[] args) {
        System.out.println(Main.parse("7", Main.Mode.DOUBLE));
    }
}
```

```sh
# Linux и macOS
java -cp 'out:../../axl-cli/build/install/axl/lib/*' Caller.java
```

```powershell
# Windows PowerShell
java -cp 'out;../../axl-cli/build/install/axl/lib/*' Caller.java
```

**01:25 · Самосборка.** Посмотрите [код анализатора](axl-compiler/src/main/axl/org/axl/compiler/check/Checker.axl).
В отдельном терминале из **корня репозитория** выполните
`./gradlew :axl-cli:verifyBootstrap :axl-cli:compileCompilerSources`
(в PowerShell замените `./gradlew` на `.\gradlew.bat`). Ожидается `BUILD SUCCESSFUL`.

**01:44 · Run в IDEA.** В примере нет проекта Gradle или Maven. IDEA запускает
классы, которые выше создала команда `axl build`.

1. В **File → Project Structure → Modules → Paths** выберите **Use module compile output path**.
   В **Output path** укажите каталог `samples/showcase/out` с файлом `app/Main.class`.
2. В **Dependencies → + → JARs or Directories** добавьте из
   `axl-cli/build/install/axl/lib` файлы `axl-runtime-0.4.0.jar` и `jspecify-1.0.1.jar`.
   Нажмите **Apply → OK**.
3. Нажмите ▶ рядом с `fn main()` в `Main.axl` и выберите **Run**. В окне **Run**
   должны появиться те же три строки, а код завершения должен быть 0.
   После изменения исходника повторите `axl --no-daemon build src -s generated -d out`
   перед следующим запуском.

</details>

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
