<div align="center">

# Smart Dustbin

**A touch-free, self-monitoring waste bin built on the STM32F103, with an OLED display, PIN keypad and a Bluetooth Android app.**

![MCU](https://img.shields.io/badge/MCU-STM32F103C8T6-03234B?logo=stmicroelectronics&logoColor=white)
![Firmware](https://img.shields.io/badge/Firmware-C%20%2F%20STM32%20HAL-00599C?logo=c&logoColor=white)
![App](https://img.shields.io/badge/App-Kotlin%20%2F%20Jetpack%20Compose-7F52FF?logo=kotlin&logoColor=white)
![Android](https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white)
![License](https://img.shields.io/badge/License-MIT-green)

<img src="docs/media/lid-demo.gif" alt="Lid closing and opening on command from the Android app" width="300">
&nbsp;&nbsp;
<img src="docs/media/mobile-app.jpg" alt="SmartBin Android app connected to the bin" width="400">

*Left: the lid driven from the app over Bluetooth. Right: the live dashboard on the phone.*

</div>

---

## Contents

- [Overview](#overview)
- [Features](#features)
- [Gallery](#gallery)
- [Parts list](#parts-list)
- [Pin setup](#pin-setup)
- [Methodology](#methodology)
- [Getting started](#getting-started)
- [How to use](#how-to-use)
- [Bluetooth protocol](#bluetooth-protocol)
- [Configuration](#configuration)
- [Project structure](#project-structure)
- [Troubleshooting](#troubleshooting)
- [Known limitations](#known-limitations)
- [License](#license)

## Overview

Smart Dustbin opens its lid when a hand comes near, measures how full it is, and reports its status to a phone. When the bin is full, the hand sensor is locked so nobody can overfill it. The lid can still be opened with a PIN or from the app, so the bin can be emptied.

The project has two parts:

| Part | Folder | Built with |
|---|---|---|
| Bin firmware | [`Smart Dustbin Stm32`](Smart%20Dustbin%20Stm32) | C, STM32 HAL, STM32CubeMX, Keil MDK-ARM |
| Android app (*SmartBin*) | [`Smart Dustbin Mobile App`](Smart%20Dustbin%20Mobile%20App) | Kotlin, Jetpack Compose, Material 3 |

## Features

**On the bin**

- **Touch-free lid:** opens slowly when a hand is within 5 inches (12.7 cm) and closes 5 seconds after it moves away.
- **Fill-level sensing:** a second ultrasonic sensor inside the bin reports 0–100 %.
- **Full-bin lock:** at 90 % or more, the hand sensor is disabled and the display shows a `FULL!` alert.
- **PIN access:** a 4×4 keypad opens or closes the lid at any time, even when the bin is full. A lid opened by PIN stays open until the PIN is entered again.
- **Climate monitoring:** temperature and humidity from a DHT11, refreshed every 2 seconds.
- **Animated OLED:** live readings, lid and Bluetooth animations, a clock and a custom message.

**In the app**

- Animated bin showing the live fill level and lid position
- Open and close buttons for the lid
- Temperature (°C / °F), humidity and recent history charts
- Full-bin alert with an adjustable threshold
- Clock sync and custom message upload to the OLED
- Serial console and protocol settings for debugging
- Demo mode for trying the app without any hardware
- Light and dark themes

## Gallery

<div align="center">

| Lid closed | Lid open | Wiring |
|:---:|:---:|:---:|
| <img src="docs/media/bin-closed.jpg" alt="Front of the bin with the lid closed" width="250"> | <img src="docs/media/bin-open.jpg" alt="Bin with the lid open showing the servo and level sensor" width="250"> | <img src="docs/media/wiring.jpg" alt="Back of the bin showing the STM32 and breadboard wiring" width="250"> |

| Inside and wiring tour | Photo slideshow |
|:---:|:---:|
| <img src="docs/media/inside-tour.gif" alt="Video tour of the inside of the bin and its wiring" width="250"> | <img src="docs/media/gallery.gif" alt="Slideshow of the project photos" width="333"> |

[Watch the full demo video](docs/media/demo.mp4)

</div>

## Parts list

| # | Component | Qty | Purpose |
|:-:|---|:-:|---|
| 1 | STM32F103C8T6 "Blue Pill" board | 1 | Main controller |
| 2 | HC-SR04 ultrasonic sensor | 2 | Hand detection (front) and fill level (inside) |
| 3 | Micro servo motor (SG90 class) | 1 | Moves the lid |
| 4 | DHT11 module | 1 | Temperature and humidity |
| 5 | 0.96" SSD1306 OLED, 128×64, I²C | 1 | Display |
| 6 | 4×4 membrane keypad | 1 | PIN entry |
| 7 | HC-05 Bluetooth module | 1 | Link to the Android app |
| 8 | ST-Link V2 | 1 | Flashing the firmware |
| 9 | Breadboard and jumper wires | – | Connections |
| 10 | 5 V supply | 1 | Power |
| 11 | Bin body, hinge and lid push rod | 1 | Enclosure and lid mechanism |

## Pin setup

All pins match [`main.h`](Smart%20Dustbin%20Stm32/Core/Inc/main.h) and [`Dustbin.ioc`](Smart%20Dustbin%20Stm32/Dustbin.ioc).

### Sensors, servo, display and Bluetooth

| Module | Module pin | STM32 pin | Peripheral / mode |
|---|---|:-:|---|
| **HC-SR04, hand (front)** | TRIG | `PB12` | GPIO output |
| | ECHO | `PB13` | GPIO input |
| **HC-SR04, level (inside)** | TRIG | `PB14` | GPIO output |
| | ECHO | `PB15` | GPIO input |
| **Servo** | Signal | `PA8` | TIM1 CH1, 50 Hz PWM |
| **DHT11** | DATA | `PB0` | GPIO, single-wire |
| **SSD1306 OLED** | SCL | `PB6` | I2C1, 400 kHz |
| | SDA | `PB7` | I2C1, address `0x78` (8-bit) |
| **HC-05** | RXD | `PA9` | USART1 TX, 9600 baud |
| | TXD | `PA10` | USART1 RX, 9600 baud |

### 4×4 keypad

Keypad pin 1 is the leftmost pin with the keys facing you.

| Keypad pin | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 |
|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| **Line** | R1 | R2 | R3 | R4 | C1 | C2 | C3 | C4 |
| **STM32 pin** | `PA7` | `PA6` | `PA5` | `PA4` | `PA3` | `PA2` | `PA1` | `PA0` |

Rows are push-pull outputs. Columns are inputs with internal pull-downs, so no external resistors are needed.

### Recommended power connections

| Module | Supply |
|---|---|
| HC-SR04 ×2, servo, HC-05 | 5 V |
| DHT11, OLED | 3.3 V |

> [!IMPORTANT]
> - Connect **all grounds together**: STM32, sensors, servo and power supply.
> - Power the servo from the 5 V supply, not from the board's 3.3 V pin. Its current spikes can reset the MCU.
> - Keep the DHT11 at 3.3 V. `PB0` is not a 5 V tolerant pin.

## Methodology

### System architecture

```mermaid
flowchart LR
    subgraph Inputs
        H[HC-SR04<br/>hand sensor]
        L[HC-SR04<br/>level sensor]
        D[DHT11]
        K[4x4 keypad]
    end
    subgraph Controller
        M[STM32F103C8T6]
    end
    subgraph Outputs
        S[Servo and lid]
        O[SSD1306 OLED]
    end
    H --> M
    L --> M
    D --> M
    K --> M
    M -->|PWM| S
    M -->|I2C| O
    M <-->|UART 9600| B[HC-05]
    B <-->|Bluetooth SPP| A[Android app]
```

### Control flow

The firmware runs one continuous loop. Incoming Bluetooth bytes are stored by a UART interrupt, so commands are not lost while sensors are being read.

```mermaid
flowchart TD
    A([Power on]) --> B[Initialise peripherals<br/>close lid, show READY]
    B --> C[Process Bluetooth commands]
    C --> D[Scan keypad and check PIN]
    D --> E{Hand within 12.7 cm?}
    E -->|Yes| F{Bin 90% full or more?}
    F -->|No| G[Open lid or keep it open]
    F -->|Yes| H{Lid open, not held by PIN or app,<br/>no hand accepted for 5 s?}
    E -->|No| H
    H -->|Yes| I[Close lid]
    H -->|No| J[Measure fill level]
    G --> J
    I --> J
    J --> K[Read DHT11 every 2 s]
    K --> L[Update OLED]
    L --> M[Send telemetry every 300 ms]
    M --> C
```

### How each measurement works

**Distance.** Each HC-SR04 gets a 10 µs trigger pulse. TIM3 runs at 1 MHz and times the echo:

$$d_{cm} = \frac{t_{echo}\,(\mu s)}{58}$$

**Fill level.** The inside sensor faces down into the bin. A distance of 25 cm means empty, and 2.54 cm (1 inch) or less means full:

$$Level\,(\%) = \frac{25 - d}{25 - 2.54} \times 100$$

The result is limited to 0–100 %. Invalid readings are retried once and then ignored, so the last good value is kept.

**Lid position.** TIM1 produces a 50 Hz PWM signal. Pulse widths of 500–2500 µs map to 0–180°. The lid is closed at 0° and open at 90°. The pulse changes by 15 µs every 20 ms, so a full move takes about 1.4 seconds.

**Keypad.** Rows are driven high one at a time while the columns are read. A key counts only if it is still pressed 20 ms later. The keypad is polled several times per loop so that short presses are not missed.

**Temperature and humidity.** The DHT11's 40-bit frame is decoded and checked against its checksum. If a read fails, the previous values stay on screen.

### Lid control rules

| Opened by | Works when full? | Closes |
|---|:-:|---|
| Hand sensor | No | 5 s after the hand leaves, or at once if the PIN is entered |
| Keypad PIN | Yes | Stays open until the PIN is entered again or the app closes it |
| Android app | Yes | Stays open until closed from the app or keypad |

After a close from the app or keypad, the hand sensor is ignored for 2 seconds so the lid does not reopen immediately.

## Getting started

```bash
git clone https://github.com/sanaulislamzihad/Smart-Dustbin.git
```

### 1. Flash the firmware

Connect the ST-Link V2 to the board:

| ST-Link | Blue Pill |
|---|---|
| SWDIO | `PA13` (DIO) |
| SWCLK | `PA14` (CLK) |
| RST | `NRST` (R) |
| GND | GND |
| 3.3V | 3.3V (only if the board has no other supply) |

**Option A: use the prebuilt file**

1. Open STM32CubeProgrammer or ST-LINK Utility.
2. Set the connection mode to **Connect under reset**.
3. Load [`Dustbin_keypad_fix.hex`](Dustbin_keypad_fix.hex), then program and verify.
4. Press the reset button. The OLED shows `Smart Bin` and `READY...`.

**Option B: build from source**

1. Install Keil MDK-ARM with Arm Compiler 6, plus the `Keil.STM32F1xx_DFP` and `ARM.CMSIS` packs.
2. Open `Smart Dustbin Stm32/MDK-ARM/Dustbin.uvprojx`.
3. Press **F7** to build and **F8** to flash.

> [!NOTE]
> The firmware disables the SWD debug pins after start-up. To flash the board again, use **Connect under reset**, or set `BOOT0` to 1 and press reset first.

### 2. Install the Android app

You need a phone with Android 8.0 or later.

**Option A: install the APK.** Copy [`SmartBin-v1.0.0-debug.apk`](release/SmartBin-v1.0.0-debug.apk) to the phone and open it. Allow installation from unknown sources if asked.

**Option B: build from source.** Open `Smart Dustbin Mobile App` in Android Studio and press **Run**, or use JDK 17 and the Android SDK (API 35) from a terminal:

```bash
cd "Smart Dustbin Mobile App"
./gradlew assembleDebug        # build the APK
./gradlew testDebugUnitTest    # run the packet parser tests
```

On Windows, use `gradlew.bat`.

### 3. Connect the phone

1. Power the bin. The HC-05 LED blinks quickly.
2. Pair with **HC-05** in the phone's Bluetooth settings. The PIN is usually `1234` or `0000`.
3. Open SmartBin, tap the Bluetooth button at the top, and choose **HC-05**.
4. The OLED shows `BT CONNECTED`. The app then syncs the clock and starts showing live data.

## How to use

### Throwing something away

1. Hold your hand within 5 inches (12.7 cm) of the front sensor.
2. The lid opens. Drop the waste in.
3. Move your hand away. The lid closes after 5 seconds.

### Using the keypad

The default PIN is `1111`.

| Keys | Action |
|---|---|
| `1` `1` `1` `1` `*` | Open the lid and keep it open, or close it if it is already open |
| `*` | Enter |
| `#` | Clear the digits typed so far |

### Emptying a full bin

1. At 90 % the OLED shows `FULL!` and the hand sensor stops opening the lid.
2. Enter `1111*`, or tap **Open** in the app. The lid stays open either way.
3. Empty the bin, then enter `1111*` again or tap **Close**. Normal operation returns once the level drops below 90 %.

### What the display shows

The top bar always shows temperature, humidity, fill level and Bluetooth status. After 5 seconds without activity, the main area rotates through `USE ME`, `WAVE HAND!`, the clock and your custom message.

### Using the app

| To do this | Use |
|---|---|
| Open or close the lid | **Open** / **Close** on the Lid Status card |
| Change the OLED message | Type up to 44 characters, then **Upload** |
| Set the bin's clock | **Sync Clock** (also runs on every connection) |
| Switch °C / °F | The unit button on the Temp card |
| View raw data or send commands | The console button at the top |
| Try it without hardware | **Live Demo Simulation** in the Bluetooth panel |

## Bluetooth protocol

Plain text over Bluetooth serial (SPP) at 9600 baud, 8N1, one message per line.

**Bin to phone, about every 300 ms:**

```text
level,temperature,humidity,lid
56,23,63,OPEN
```

**Phone to bin:**

| Command | Action |
|---|---|
| `OPEN` or `1` | Open the lid and hold it open |
| `CLOSE` or `0` | Close the lid |
| `SYNC:HH:MM:SS` | Set the clock (24-hour format) |
| `AD:<text>` | Set the OLED message, up to 44 ASCII characters |
| `BT_CONN` / `BT_DISC` | Tell the bin that the app connected or disconnected |

Any Bluetooth serial terminal can be used for testing.

## Configuration

Main settings are at the top of [`main.c`](Smart%20Dustbin%20Stm32/Core/Src/main.c). Rebuild and flash after changing them.

| Constant | Default | Meaning |
|---|:-:|---|
| `PIN_CODE` | `"1111"` | Keypad PIN (4 characters) |
| `HAND_DISTANCE_CM` | `12.7` | Hand detection range (5 inches) |
| `EMPTY_CM` | `25.0` | Sensor distance when the bin is empty |
| `FULL_CM` | `2.54` | Sensor distance when the bin is full |
| `LID_OPEN_ANGLE` / `LID_CLOSE_ANGLE` | `90` / `0` | Servo angles |
| `SERVO_STEP_US` / `SERVO_STEP_MS` | `15` / `20` | Lid speed: pulse change per step and time per step |
| `LID_AUTO_CLOSE_MS` | `5000` | Delay before the lid closes (hand sensor only) |
| `LID_RETRIGGER_MS` | `2000` | Hand sensor pause after a manual close |
| `IDLE_DELAY_MS` | `5000` | Time before the idle screens start |

For a different bin, measure the distance from the inside sensor to the floor and set `EMPTY_CM` to that value.

## Project structure

```text
Smart-Dustbin/
├── Smart Dustbin Stm32/            STM32 firmware
│   ├── Core/Src/main.c             Main application logic
│   ├── Core/Src/ssd1306.c          OLED driver
│   ├── Core/Src/fonts.c            OLED fonts
│   ├── Core/Inc/main.h             Pin definitions
│   ├── Drivers/                    STM32 HAL and CMSIS libraries
│   ├── MDK-ARM/Dustbin.uvprojx     Keil project
│   └── Dustbin.ioc                 STM32CubeMX configuration
├── Smart Dustbin Mobile App/       Android app
│   └── app/src/main/java/com/smartbin/app/
│       ├── bluetooth/              Bluetooth connection handling
│       ├── data/                   Telemetry parser
│       ├── model/                  Data models
│       ├── ui/                     Compose screens and components
│       └── viewmodel/              App state and commands
├── release/                        Prebuilt APK
├── docs/media/                     Photos, GIFs and demo video
├── Dustbin_keypad_fix.hex          Prebuilt firmware
└── README.md
```

## Troubleshooting

| Problem | Try this |
|---|---|
| ST-Link cannot find the board | Use **Connect under reset**, or set `BOOT0` to 1 and reset |
| OLED stays blank | Check SCL on `PB6` and SDA on `PB7`. Some modules use address `0x7A`; change `SSD1306_I2C_ADDR` in `ssd1306.h` |
| Board resets when the lid moves | Give the servo a stronger 5 V supply and share the ground |
| Lid does not open for a hand | Check whether the bin is at 90 % or more, then check `PB12` and `PB13` |
| Fill level is wrong | Set `EMPTY_CM` to your bin's depth and keep wires out of the sensor's path |
| Temperature stays at 0 | Check the DHT11 data wire on `PB0` |
| App connects but shows no data | Swap TXD and RXD, and confirm the HC-05 runs at 9600 baud |
| App cannot connect | Pair the HC-05 first and make sure no other phone is using it |
| Keypad gives wrong keys | Check the ribbon direction against the keypad pin table |

## Known limitations

- The PIN is fixed in the firmware and can only be changed by reflashing.
- The clock is lost when the bin loses power. It is set again when the app connects.
- The app's full-bin banner shows an outdated PIN hint (`1234#`). The correct entry is `1111*`.
- The app's alert threshold changes only the app. The bin itself always locks at 90 %.
- Bluetooth range is limited to nearby use, and the app must be open to show alerts.

## License

The project is released under the [MIT License](LICENSE). Third-party code keeps its own license:

- **SSD1306 OLED driver and fonts** (`ssd1306.c`, `ssd1306.h`, `fonts.c`, `fonts.h`) by Tilen Majerle and Alexander Lutsai: GNU GPL v3 or later
- **STM32 HAL and CMSIS** by STMicroelectronics and Arm: see the license files in [`Drivers`](Smart%20Dustbin%20Stm32/Drivers)
