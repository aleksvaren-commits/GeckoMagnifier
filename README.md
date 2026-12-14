# Gecko Magnifier — Android MVP source

**Version:** 0.1.2  
**Target device:** Geckotouch interactive panel, Android 14, landscape, 3840×2160 @ 60 Hz  
**Application ID:** `com.geckotouch.magnifier`

## Что входит в 0.1.2

- Исходный Android Studio / Kotlin-проект из версии 0.1.0.
- GitHub Actions workflow для автоматической сборки debug APK.
- Версия приложения обновлена до `0.1.2` (`versionCode = 2`).
- Автоматическая публикация APK как GitHub Actions Artifact.

## Текущая функциональность MVP

- В качестве механизма увеличения используется системная Android Accessibility Magnification.
- Плавающая зелёная кнопка `G`, которую можно перемещать по экрану.
- Панель управления: включение/выключение увеличения, изменение масштаба и сброс.
- Диапазон увеличения: 2.0×–5.0× с шагом 0.5×.
- Клавиши пульта: D-pad перемещает центр увеличения; Enter/OK включает/выключает; Plus/Minus меняют масштаб; Back/Escape сбрасывает увеличение.

## Важное ограничение

Текущая версия реализует **полноэкранное системное увеличение вокруг перемещаемого центра**. Отдельная круглая или прямоугольная линза поверх изображения пока **не реализована**. Это следующий отдельный этап разработки, если тестирование подтвердит, что нужна именно независимая область-лупа.

Работа зависит от того, предоставляет ли прошивка Geckotouch Android 14 сторонним Accessibility Services доступ к `MagnificationController`. Это необходимо проверить на панели.

## Сборка APK через GitHub Actions

Gradle Wrapper в архив не включён: workflow самостоятельно устанавливает Gradle 8.9, JDK 17 и Android SDK Platform 35. Поэтому для сборки через GitHub не требуется настраивать Android Studio на компьютере.

1. Распакуйте архив.
2. Создайте новый GitHub-репозиторий, например `GeckoMagnifier`.
3. Загрузите **содержимое папки `GeckoMagnifier`** в корень репозитория (вместе с `.github`).
4. Откройте вкладку **Actions** в репозитории.
5. Выберите workflow **Build Gecko Magnifier APK** и нажмите **Run workflow**. При последующих push в `main` или `master` сборка запустится автоматически.
6. Откройте завершённый запуск workflow и скачайте artifact `GeckoMagnifier-0.1.2-debug` внизу страницы.
7. Распакуйте artifact — внутри будет `app-debug.apk`.

Если GitHub предложит разрешить Actions для репозитория, разрешите запуск workflow.

## Локальная сборка через Android Studio

Откройте папку проекта в Android Studio с JDK 17 и Android SDK Platform 35. Поскольку Wrapper не включён, для локальной сборки потребуется установленный Gradle 8.9 (или настройка локального Gradle в Android Studio). Основной проверенный сценарий поставки в этом архиве — GitHub Actions.

## Установка и активация на панели

1. Установите `app-debug.apk` на панель Geckotouch Android 14.
2. Запустите Gecko Magnifier.
3. Нажмите **ОТКРЫТЬ НАСТРОЙКИ ДОСТУПНОСТИ**.
4. Включите службу **Gecko Magnifier control**.
5. Вернитесь на главный экран: должна появиться плавающая кнопка `G`.
6. Проверьте управление касанием, затем USB HID-пультом.

## Приёмочные проверки на устройстве

- Служба отображается в настройках специальных возможностей и включается.
- Плавающая кнопка отображается поверх обычного приложения и перемещается.
- Увеличение и сброс работают без аварийного завершения приложения.
- D-pad перемещает центр увеличения, когда режим активен.
- Пульт передаёт стандартные Android KeyEvent.
- Проверить, увеличиваются ли HDMI-вход и беспроводная трансляция: отдельные аппаратные video planes могут обходить системный accessibility magnifier.
- Оценить плавность, задержку касания и нагрев на реальной панели 4K/60.

## Брендбук

Использованы значения из Geckotouch Brandbook 2.0:

- SGBUS Green: `#60D812`
- Office Green: `#067D06`
- Outer Space: `#474747`
- White: `#FFFFFF`
- Фирменный шрифт: Mulish.

В исходнике пока используется системный sans-serif, так как отдельный файл Mulish не был предоставлен. Заменить после получения лицензированного файла шрифта.

## Статус проверки

Архив содержит исходный код и конфигурацию CI. APK в этой среде не собирался, а работа на физической панели не проверялась. Первый реальный результат сборки будет доступен в GitHub Actions после загрузки проекта.


## Build pipeline note (0.1.2)

The GitHub Actions workflow uses `android-actions/setup-android@v4`. Do not downgrade this step to `@v3`: older versions may request the removed Android SDK `tools` package and fail with `Failed to find package 'tools'`. The current workflow installs only `platforms;android-35` and `build-tools;35.0.0` after SDK setup.
