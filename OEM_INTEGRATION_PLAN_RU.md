# Gecko Magnifier 0.4.0 — Native Magnification / OEM plan

## Цель
Проверить системный механизм увеличения Android 14 вместо MediaProjection + TYPE_APPLICATION_OVERLAY. Это устраняет самозахват изображения линзы из архитектуры прототипа: приложение больше не захватывает экран и не рисует собственное увеличенное изображение.

## Что есть в 0.4.0
- AccessibilityService с `canControlMagnification=true`.
- Вызовы публичного API `AccessibilityService.MagnificationController.setMagnificationConfig()` (API 33+).
- Кнопка системного полноэкранного увеличения 2×.
- Попытка включить оконное увеличение 2× только при наличии `PackageManager.FEATURE_WINDOW_MAGNIFICATION`.
- Изменение масштаба 2–5× и выключение увеличения.
- Предыдущий MediaProjection-прототип оставлен отдельно для сравнительного теста; не запускайте его одновременно с Native Magnification.

## Ограничения публичного API
- Управление доступно только после включения AccessibilityService пользователем/администратором устройства.
- Оконный режим доступен только если прошивка объявляет `FEATURE_WINDOW_MAGNIFICATION`.
- Публичный API не даёт приложению произвольно задать круглую маску или собственный дизайн системного окна увеличения.
- Поэтому 0.4.0 — проверка системного пути, а не реализация фирменной круглой линзы.
- Если экран настроек специальных возможностей падает на Geckotouch, APK сам по себе не может безопасно обойти этот системный сбой.

## Тестовый план
1. Установить APK на Android Studio Emulator с API 34/35.
2. Открыть «Настройки специальных возможностей» и включить Gecko Magnifier.
3. Вернуться в приложение и нажать «Включить системное увеличение 2×».
4. Убедиться, что увеличивается весь экран без чёрного прямоугольника и без мерцания Overlay.
5. Проверить кнопку выключения.
6. Нажать проверку оконной лупы. Если функция не объявлена, приложение должно сообщить, что оконный режим недоступен.
7. Отдельно повторить на Geckotouch SL 14. Если Settings снова падает — остановиться, не пытаться вручную править secure settings или обходить системные разрешения.

## Что требуется от OEM Geckotouch

### Вариант A — включить/починить штатную подсистему
- Проверить реализацию `AccessibilityManagerService` и magnification framework в сборке Android 14.
- Проверить, что `MagnificationController` подключается и принимает конфигурацию от сервиса с `CAPABILITY_CAN_CONTROL_MAGNIFICATION`.
- Проверить, присутствует ли `FEATURE_WINDOW_MAGNIFICATION` в PackageManager feature list.
- Проверить падение Settings при открытии Accessibility service: предоставить `logcat` и stack trace, исправить системный Settings/Accessibility provider.
- Если оконное увеличение реализовано, предоставить OEM-настройку его размеров, позиции и системной кнопки управления.

### Вариант B — собственная системная линза Gecko
Если стандартное оконное увеличение не даёт требуемую геометрию, OEM должен встроить Gecko magnifier в системный слой (SystemUI / WindowManager / SurfaceFlinger integration). Требуется:
- получать отображаемые display layers через доверенный системный интерфейс, а не MediaProjection;
- исключать слой самой линзы из исходного изображения на уровне compositor;
- выводить отдельную compositor surface с круглой/прямоугольной маской;
- связать перемещение и масштаб с input events / IR key events;
- обеспечить корректное поведение при повороте, смене разрешения, secure layers и системных диалогах.

Конкретная точка интеграции зависит от исходников BSP/CVTE и патчей Amlogic; по одному APK определить её нельзя.

## Данные, которые нужно запросить у Geckotouch/CVTE
- точный Android 14 BSP/branch и CVTE SDK release;
- наличие исходников framework/base, packages/SystemUI и vendor display/compositor components;
- полный `build fingerprint`, `ro.build.version.release`, `ro.build.version.sdk`, `ro.product.board`, `ro.hardware`;
- `dumpsys package features` или эквивалентный список system features;
- `dumpsys accessibility` и `dumpsys window`;
- `logcat` при открытии Accessibility Settings и при включении службы;
- подтверждение, поддерживает ли прошивка Window Magnification.

## Решение по результату
- Если fullscreen magnification работает — системный путь подтверждён, затем проверяем оконный режим.
- Если fullscreen работает, а window feature отсутствует — нужен OEM-порт/включение Window Magnification либо своя системная реализация.
- Если Settings падает до включения службы — сначала исправление прошивки; разработку формы линзы пока не продолжаем.
- Если API возвращает false/ошибку при активной службе — OEM должен проверить framework magnification backend.
