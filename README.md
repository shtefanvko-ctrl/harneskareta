# MicroCore Genesis

Experimental Rust foundation for a decentralized service environment. No currency or token.

Initial scope: local identity, signatures and hashes. Includes a local SQLite signed-event journal with replay. No production deployment, persistent keys, peer networking, consensus or authorization yet.

Roadmap: canonical signed events and replay protection; local storage; authenticated peer discovery and synchronization; scoped permissions; JSON API; web and native clients; communities, contacts, KARETA, Hermes and CARAT integration.

**Направление клиента:** открытые и независимые площадки, добавление по QR
после подтверждения домена, затем поиск актуального маршрута доверенного
узла, затем сценарий «заявка → принятие → статус». Добавление площадки
не открывает её доступ к личным данным. Карета не является обязательным
центром. См. [архитектуру](docs/ARCHITECTURE.md) и
[очередь ближайших выпусков](docs/ECOSYSTEM.md#вход-на-площадки-очередь-ближайших-выпусков).

**Что уже сделано:** тестовые Linux-узлы и APK 0.4-lan-lab с
автоподключением к сохранённому адресу. В 0.5-qr-lab добавлены список площадок и QR; поиск после изменения
адреса ещё не реализован. Приём на физическом телефоне
не подтверждён сборкой или Linux-тестом.


Run `cargo test --workspace --locked` with a Rust toolchain. Dependencies are locked but not yet audited. Never commit real keys or personal data. Public development repository; no open-source license granted for original project code at this stage.

Linux test-node identity: `cargo run --locked --bin microcore-node -- id ./device-state-a`.
The node prints only its public ID. Run it again with the same directory to
check persistence; a different private directory represents a separate device.
The Linux backend uses file permissions, not encryption at rest. Use test data only.

Linux loopback transport probe (synthetic data only): build with
`cargo build --locked --bin microcore-probe --bin microcore-node`.
Create two identities with `microcore-node id ./device-state-a` and
`microcore-node id ./device-state-b`. In one terminal, run
`microcore-probe listen ./device-state-a 127.0.0.1:0 B_PUBLIC_ID`.
When it prints `READY A_PUBLIC_ID LOCAL_SOCKET`, run
`microcore-probe ping ./device-state-b 127.0.0.1:0 A_PUBLIC_ID LOCAL_SOCKET`
in a second terminal. The probe transfers no journal or user data.

The Linux acceptance test is reproducible with
`cargo test --locked --test linux_nodes -- --nocapture`.
It starts separate local processes with separate SQLite journals and keys,
tests bidirectional catch-up after both disconnect and restart, and uses
only synthetic data. Run `microcore-node lab-help` to see the loopback
test commands.

## Android ARM64: local test node (P1.1)

`bash android/build-lab-apk.sh` produces
`target/android-lab/MicroCore-Test.apk` on Linux x86-64. Requirements: the Rust
`aarch64-linux-android` target, JDK and zip, Android platform 35, build-tools
35.0.0 and NDK 29.0.14206865. Set `ANDROID_HOME` to the Android SDK root.
CI also builds, verifies and uploads the APK as `MicroCore-Test-arm64`;
CI signing keys are per run, so APKs from different runs are not in-place updates.

For the local storage check on an ARM64 test phone (Android 9+), install the APK, note its public
device ID, press «Записать тестовое событие», force-stop the app and open it
again. The ID and count must match. The app stores a key and signed SQLite
journal in its app-private no-backup directory. The original 0.1-lab had no network permission;
the test app does not require Termux, root or SSH. Keystore, identity
recovery and QR are not included. Uninstalling or clearing app data
loses this test identity and journal. Use synthetic data only.

### P1.2: ручное испытание в одной сети Wi-Fi

1. Откройте APK `0.2-lan-lab` и скопируйте **публичный ID телефона**.
2. На тестовом Linux-хосте (не в каталоге рабочей Кареты) запустите из
   репозитория, подставив его частный IPv4 и открытый для этой локальной
   сети UDP-порт:
   ```sh
   cargo run --locked --bin microcore-node -- lab-offer-lan ./device-state-lan 192.168.1.10:9933 PHONE_PUBLIC_ID
   ```
3. Введите в приложение **публичный ID Linux** и адрес из строки `READY`.
   Нажмите «Получить тестовое событие». Linux должен показать `ACK 1`,
   телефон — одно сохранённое событие.
4. Запустите ту же команду повторно, снова нажмите кнопку. Должно быть
   `ACK 0`, счётчик останется равным одному. Не меняйте каталог состояния:
   в нём сохраняется публичная идентичность Linux-узла.

Узел ждёт одно подключение до 30 секунд. Не открывайте этот порт в интернет
и не отключайте защиту сети. Тест использует только частный IPv4, без
relay, автоматического поиска, QR, удалённого доступа и production
данных. Старый офлайн APK не умеет подключаться. Установить обновление
поверх предыдущего APK можно только при совпадении подписи сборщика.

### P1.3: обратный обмен с телефона на Linux

В APK `0.3-lan-lab` введите те же публичный ID Linux и адрес. На Linux
запустите из репозитория (как прежде, только частный IPv4 и отдельный
тестовый каталог):

```sh
cargo run --locked --bin microcore-node -- lab-receive-lan ./device-state-lan 192.168.1.10:9933 PHONE_PUBLIC_ID
```

После `READY` нажмите «Отправить тестовое событие». При первой записи
терминал Linux покажет `COMMITTED 1`, при повторном запуске команды и
отправке с тем же ключом телефона — `COMMITTED 0`. Android отправляет
фиксированное синтетическое событие, не локальную историю и не файлы.
Телефону не нужен слушающий порт. Журнал приёма Linux находится в
`device-state-lan/lan-trial-received.sqlite`, отдельно от Кареты.
Для обратного теста нужен новый APK; кнопка приёма по-прежнему работает
со старой командой `lab-offer-lan`.

### P1.4: автоподключение сохранённого узла

Для проверки в той же локальной сети запустите тестовое окно на Linux:

```sh
cargo run --locked --bin microcore-node -- lab-offer-lan-window ./device-state-lan 192.168.1.10:9933 PHONE_PUBLIC_ID
```

Введите адрес и публичный ID из `READY` в APK `0.4-lan-lab`, нажмите
«Доверять узлу и подключаться автоматически». Сохраняется одна явно
выбранная пара ID + адрес, привязанная к ключу этого телефона. После
успешного обмена приложение перепроверяет связь через 30 секунд. При
ошибке ждёт 2, 4, 8, 16, затем 30 секунд. Автоматически только получает
синтетические данные; отправка остаётся ручной. При сворачивании новые
попытки не начинаются, начатая ограниченная попытка может завершиться.
«Отключить автоподключение» удаляет сохранённый адрес и доверие, но не
удаляет историю или ключ.

Чтобы проверить обрыв, на Linux нажмите Ctrl+C и снова запустите команду
с теми же адресом и каталогом. Счётчик на телефоне не должен расти от
повторных получений. Окно Linux завершается через пять минут или после
64 итераций. Это тест, не фоновый сервис; не открывайте порт в интернет.
При смене адреса подтвердите новый маршрут вручную.

### P1.5: QR на Android

В лабораторной сборке `0.5-qr-lab` кнопка «Сканировать QR» распознаёт
два разных типа. HTTPS-домен открывает диалог добавления площадки.
Для открытия публичного сайта требуется отдельное нажатие на карточку;
MicroCore не даёт площадке доступ к своим журналам. Добавленные карточки
можно убрать долгим нажатием.

LAN-приглашение `microcore://lan/v1/<public-id>?route=<private-ip>:<port>`
заполняет тестовые поля после подтверждения; затем пользователь явно
подключается или сохраняет доверие. На Linux из этого checkout:

```sh
bash tools/linux-lab-qr.sh 192.168.1.10:9933 PHONE_PUBLIC_ID
```

Нужен `qrencode`. Узел с ограниченным временем выдаёт только синтетические
данные. Камера используется локально, кадры не отправляются. Библиотека
распознавания: [ZXing Core 3.5.3](https://github.com/zxing/zxing/tree/zxing-3.5.3),
лицензия [Apache 2.0 и дополнительные уведомления](android/zxing-LICENSE.txt).
CI проверяет разбор тестовых QR, но не заменяет проверку камеры на телефоне.
Получение маршрута после смены IP и реальный каталог сторонних площадок
в этот шаг не входят.

### P1.6: главный экран и соединение после подтверждения LAN QR

`0.6-home-lab` показывает состояние связи, сканер QR и карточки площадок
на главной. «Диагностика» раскрывает ручной ввод ID/IP и тестовые операции.
После LAN QR кнопка «Сохранить и подключиться» сохраняет подтверждённый
маршрут и сразу пробует получить тестовое событие. Автоповторы идут только
на видимом экране. Для этого выпуска Linux по-прежнему должен допустить
публичный ID телефона; новый взаимный допуск без ручного ввода и поиск после
смены IP пока не реализованы. Площадки и LAN остались разными сценариями.

### P1.7: площадки внутри приложения

`0.7-platform-lab` открывает карточку во внутреннем публичном просмотре
с подписью домена и кнопкой «К площадкам». В этом режиме допускается
навигация по HTTPS только на домене открытой карточки; другой домен,
загрузки, доступ к файлам и разрешения на камеру/микрофон не выдаются.
Просмотр использует отдельный профиль WebView без cookies и без моста
к ключам, заказам или истории MicroCore. Сторонние ресурсы ограничены,
поэтому некоторые публичные сайты могут отображаться не полностью.
Проверка политики URI в CI не заменяет запуск WebView на устройстве.

### P1.8: первое сопряжение без ручного ввода ID телефона

На Linux из актуального checkout запусти `bash tools/linux-lab-pair.sh`.
Если подходящих адресов несколько, передай private IPv4:port явно.
Скрипт сохраняет существующий ключ в `~/microcore-linux-lab/state`,
использует `cargo` и `qrencode`, не ставит службы.

В APK `0.8-pair-lab` отсканируй приглашение и нажми «Подключить».
Сверь полный публичный ID телефона, показанный на обоих экранах, и
введи `yes` на Linux. Приглашение действительно до 90 секунд и
погашается после одного подходящего запроса. Не публикуй его.
Сервер сохраняет один допущенный ID, переходит к тестовому журналу,
а телефон автоматически подключается к нему. Повторный запуск
скрипта держит прежний ключ и допуск. Для замены телефона сначала
явно убери файл допуска `lab-paired-peer` из тестового каталога
при выключенном узле; собственный ключ и историю не трогай.
Это лабораторный Wi-Fi: не открывай порт в интернет.

Android 0.9: «Карета → Услуги / Мастера / Организации» показывает первые
публичные карточки из локального снимка. Для проверки после состоявшейся
первой загрузки закрой APK, отключи сеть и открой раздел снова; карточки и дата
снимка должны сохраниться. Работа каталога не требует Linux-узла. Полный сайт
по-прежнему доступен отдельно, а бронирование не входит в этот тест.

В Android 0.10 стартовый экран называется «Гермес». QR доступен сразу,
поиск работает по сохранённым карточкам. Разговорный ИИ пока не подключён.

Android 0.11: нажатие на результат открывает собственную офлайн-карточку
с источником и датой снимка. Цена и свободное время не выдаются за актуальные.

### Готовый тестовый узел для Linux x86_64

В [GitHub Actions → Rust CI](https://github.com/shtefanvko-ctrl/harneskareta/actions)
открой успешный запуск для `main` и скачай артефакт
`MicroCore-Linux-x86_64` (нужен вход в GitHub). Это тестовый узел,
не установка на production. После распаковки внешнего ZIP:

```bash
tar -xzf MicroCore-Linux-x86_64.tar.gz
bash MicroCore-Linux-x86_64/start.sh
```

Для показа QR нужен `qrencode`; Cargo и sudo для запуска не нужны.
Если локальных адресов несколько, укажи частный IPv4 с портом явно.
Существующее лабораторное сопряжение сохраняется в
`~/microcore-linux-lab/state`. Режим тестовой заявки включается
`bash MicroCore-Linux-x86_64/start.sh --orders`.
Для восстановления подтверждения после смены IP нужны APK 0.21 и
обновлённый Linux-узел. Запусти `start.sh --orders` с тем же состоянием:
в окне `ORDER READY` узел объявит новый локальный адрес, а приложение
проверит прежний публичный ID и заберёт подтверждение без повторной
отправки заявки или сканирования QR. Нужна локальная сеть с разрешённым
мультикастом; без него остаётся подключение по известному адресу.

В APK 0.22 «Мой мир» показывает сохранённый статус учебной заявки
только для текущей пары устройств. Строка открывает её экран и
работает без сети; чтение статуса на главной не отправляет заявку.
Местный учебный пример и черновик услуги остаются отдельными.

APK 0.23 различает запись заявки на телефоне, получение на Linux
и принятие мастером. Если Linux уже сохранил заявку, но телефон не
получил подтверждение доставки, закрой предыдущее тестовое окно и
запусти `bash MicroCore-Linux-x86_64/start.sh --order-receipt` на
обновлённом узле с прежним состоянием. Нажми «повторить передачу»
на телефоне: это тот же запрос, без дубля или решения за мастера.

В APK 0.24 сопряжённую учебную заявку сначала можно сохранить на
телефоне без сети. Она появится в «Моём мире». Пока пользователь
не нажмёт «Передать заявку на Linux», приложение не синхронизирует
эту заявку. При отправке используется тот же сохранённый ID.

В APK 0.25 неотправленную учебную заявку можно удалить с телефона
после подтверждения. Сеть не нужна. После первой попытки передачи,
даже без квитанции, удалить её этим действием нельзя. Реальные черновики
услуг и заявки для другого сопряжения не меняются.

В APK 0.26 статус учебной заявки показывает время последней явной
попытки передачи по часам телефона, даже после перезапуска без сети.
Попытка не заменяет квитанцию Linux. Для старых записей без времени
дата не подставляется. Автоматической отправки нет.

В APK 0.27 видны оба сохранённых решения тестового мастера. С новым
тестовым Linux-пакетом в окне `--orders`: `yes` принимает заявку,
`decline` отклоняет, Enter не принимает решения. Оно сохраняется
необратимо для этой учебной записи: повторно запущенное окно выдаёт то же
решение. Для сценария отклонения обнови и APK, и тестовый Linux-бинарник;
старый сценарий принятия совместим. Рабочая Карета не участвует.

В APK 0.28 «Обновить каталог» выполняет запрос, даже если приложение
одновременно проверяет возраст локального снимка. Если запрос не удался,
продолжаем показывать последний сохранённый каталог с прежней датой.
Если каталог ещё ни разу не загрузился, приложение сообщает об этом
вместо пустого списка. Обновление не отправляет личные данные.
