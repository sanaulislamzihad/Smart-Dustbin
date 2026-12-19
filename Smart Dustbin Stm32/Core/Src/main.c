/* USER CODE BEGIN Header */
/**
  ******************************************************************************
  * @file           : main.c
  * @brief          : Main program body
  ******************************************************************************
  * @attention
  *
  * Copyright (c) 2026 STMicroelectronics.
  * All rights reserved.
  *
  * This software is licensed under terms that can be found in the LICENSE file
  * in the root directory of this software component.
  * If no LICENSE file comes with this software, it is provided AS-IS.
  *
  ******************************************************************************
  */
/* USER CODE END Header */
/* Includes ------------------------------------------------------------------*/
#include "main.h"

/* Private includes ----------------------------------------------------------*/
/* USER CODE BEGIN Includes */
#include <stdio.h>
#include <string.h>
#include "ssd1306.h"
#include "fonts.h"

/* USER CODE END Includes */

/* Private typedef -----------------------------------------------------------*/
/* USER CODE BEGIN PTD */

/* USER CODE END PTD */

/* Private define ------------------------------------------------------------*/
/* USER CODE BEGIN PD */
#define LID_OPEN_ANGLE     90
#define LID_CLOSE_ANGLE    0
#define HAND_DISTANCE_CM   12.7f  // 5 inches (5 * 2.54 cm)
#define SERVO_STEP_US      15U    // slow lid: pulse change per step (bigger = faster)
#define SERVO_STEP_MS      20U    // one step per 50 Hz servo frame -> 90 deg in ~1.4 s
#define EMPTY_CM           25.0f  // 25 cm total bin depth
#define FULL_CM            2.54f  // 1 inch from sensor = 100% FULL (1 * 2.54 cm)
#define PIN_CODE           "1111"
#define LID_AUTO_CLOSE_MS  5000U
#define LID_RETRIGGER_MS   2000U
#define IDLE_DELAY_MS      5000U
#define UART_RX_BUF_SIZE   128U
#define AD_TEXT_MAX_LEN    44U
#define KEY_SHOW_MS        2500U  // how long the OLED shows the pressed key

/* USER CODE END PD */

/* Private macro -------------------------------------------------------------*/
/* USER CODE BEGIN PM */

/* USER CODE END PM */

/* Private variables ---------------------------------------------------------*/
I2C_HandleTypeDef hi2c1;

TIM_HandleTypeDef htim1;
TIM_HandleTypeDef htim3;

UART_HandleTypeDef huart1;

/* USER CODE BEGIN PV */
static uint8_t lid_open = 0, pin_len = 0;
static uint8_t hold_open = 0;           // 0 = auto-close, 1 = held by app, 2 = held by PIN
static uint8_t bt_connected = 0, clock_synced = 0, bin_full = 0;
static char pin[5], last_key = 0;
static char key_shown = 0;              // last key pressed, shown on OLED
static uint8_t pin_result = 0;          // 0 = typing, 1 = PIN OK, 2 = wrong PIN
static uint32_t key_show_until = 0;
static int level = 0;
static float temp_c = 0, hum_pct = 0;
static uint32_t last_seen = 0, last_dht = 0, last_send = 0;
static uint32_t ultrasonic_cooldown_until = 0;
static uint32_t last_activity_tick = 0;
static uint32_t bt_anim_until = 0;
static uint32_t ad_preview_until = 0;
static uint32_t lid_close_anim_start = 0, lid_close_anim_until = 0;
static uint32_t clock_base_sec = 0, clock_base_tick = 0;
static char ad_text[AD_TEXT_MAX_LEN + 1] = "KEEP CLEAN!";

static volatile uint8_t uart_rx_ring[UART_RX_BUF_SIZE];
static volatile uint8_t uart_rx_head = 0;
static volatile uint8_t uart_rx_tail = 0;
static volatile uint32_t uart_last_rx_tick = 0;
static char uart_cmd_buf[64];
static uint8_t uart_cmd_len = 0;

/* USER CODE END PV */

/* Private function prototypes -----------------------------------------------*/
void SystemClock_Config(void);
static void MX_GPIO_Init(void);
static void MX_I2C1_Init(void);
static void MX_TIM1_Init(void);
static void MX_TIM3_Init(void);
static void MX_USART1_UART_Init(void);
/* USER CODE BEGIN PFP */

/* USER CODE END PFP */

/* Private user code ---------------------------------------------------------*/
/* USER CODE BEGIN 0 */
/* ---------- Ultrasonic ---------- */
float Ultrasonic_Read(GPIO_TypeDef *TRIG_PORT, uint16_t TRIG_PIN,
                      GPIO_TypeDef *ECHO_PORT, uint16_t ECHO_PIN)
{
    /* ------------------- CONFIGURATION ------------------- */
    TIM_HandleTypeDef *TIMER = &htim3;
    /* ----------------------------------------------------- */

    // ----- 1. Ensure timer is running -----
    HAL_TIM_Base_Start(TIMER);

    // ----- 2. Send 10us pulse on TRIG -----
    HAL_GPIO_WritePin(TRIG_PORT, TRIG_PIN, GPIO_PIN_RESET);
    HAL_Delay(1);                  // 1 ms pause before pulse
    HAL_GPIO_WritePin(TRIG_PORT, TRIG_PIN, GPIO_PIN_SET);

    // Inline 10 us delay
    __HAL_TIM_SET_COUNTER(TIMER, 0);
    while (__HAL_TIM_GET_COUNTER(TIMER) < 10);

    HAL_GPIO_WritePin(TRIG_PORT, TRIG_PIN, GPIO_PIN_RESET);

    // ----- 3. Wait for ECHO to go HIGH -----
    uint32_t timeout_us = 15000;  // 15 ms timeout (~2.5 meters)
    __HAL_TIM_SET_COUNTER(TIMER, 0);
    while (HAL_GPIO_ReadPin(ECHO_PORT, ECHO_PIN) == GPIO_PIN_RESET)
    {
        if (__HAL_TIM_GET_COUNTER(TIMER) > timeout_us)
            return -1.0f;          // Timeout, no echo
    }

    // ----- 4. Measure pulse width -----
    __HAL_TIM_SET_COUNTER(TIMER, 0);
    while (HAL_GPIO_ReadPin(ECHO_PORT, ECHO_PIN) == GPIO_PIN_SET)
    {
        if (__HAL_TIM_GET_COUNTER(TIMER) > timeout_us)
            break;                 // Timeout, prevent infinite loop
    }
    uint32_t pulse_width_us = __HAL_TIM_GET_COUNTER(TIMER);

    // ----- 5. Calculate distance in cm -----
    float distance_cm = (float)pulse_width_us / 58.0f;

    return distance_cm;
}

/* ---------- Servo ---------- */
void Servo_GotoAngle(uint8_t angle)
{
    /* ------------------- SERVO CONFIGURATION ------------------- */
    TIM_HandleTypeDef *TIMER = &htim1; // PA8, Prescaler = 7, Counter Period = 19999
    uint32_t CHANNEL = TIM_CHANNEL_1;
    /* ----------------------------------------------------------- */

    // Clamp angle
    if (angle > 180) angle = 180;

    // Start PWM
    HAL_TIM_PWM_Start(TIMER, CHANNEL);

    // Map angle (0–180) to pulse width (500–2500 µs)
    uint16_t pulse = 500 + ((uint32_t)angle * 2000) / 180;

    // Ramp slowly from the last position. After power-on the real position is
    // unknown (cur = 0), so the first move goes straight to the target.
    static uint16_t cur = 0;
    while (cur != 0 && cur != pulse)
    {
        if (cur < pulse) cur = (pulse - cur > SERVO_STEP_US) ? cur + SERVO_STEP_US : pulse;
        else             cur = (cur - pulse > SERVO_STEP_US) ? cur - SERVO_STEP_US : pulse;
        __HAL_TIM_SET_COMPARE(TIMER, CHANNEL, cur);
        HAL_Delay(SERVO_STEP_MS);
    }
    cur = pulse;
    __HAL_TIM_SET_COMPARE(TIMER, CHANNEL, pulse);

    HAL_Delay(300);  // let the servo settle
}

/* ---------- DHT11 ---------- */
uint8_t DHT11_Read_Float(float *humidity, float *temperature)
{
    /* ------------------- CONFIGURATION ------------------- */
    GPIO_TypeDef *PORT   = GPIOB;       // DHT GPIO port
    uint16_t      PIN    = GPIO_PIN_0;  // DHT GPIO pin
    TIM_HandleTypeDef *TIMER = &htim3;  // Timer used for microsecond delay
    /* ----------------------------------------------------- */

    uint8_t data[5] = {0};
    GPIO_InitTypeDef GPIO_InitStruct;

    // ----- 1. Start signal -----
    GPIO_InitStruct.Pin   = PIN;
    GPIO_InitStruct.Mode  = GPIO_MODE_OUTPUT_PP;
    GPIO_InitStruct.Pull  = GPIO_NOPULL;
    GPIO_InitStruct.Speed = GPIO_SPEED_FREQ_LOW;
    HAL_GPIO_Init(PORT, &GPIO_InitStruct);

    HAL_GPIO_WritePin(PORT, PIN, GPIO_PIN_RESET);
    HAL_Delay(20);           // ≥18ms start pulse
    HAL_GPIO_WritePin(PORT, PIN, GPIO_PIN_SET);

    // Inline 30 us delay
    if (TIMER->State == HAL_TIM_STATE_RESET || TIMER->State == HAL_TIM_STATE_READY)
        HAL_TIM_Base_Start(TIMER);
    __HAL_TIM_SET_COUNTER(TIMER, 0);
    while (__HAL_TIM_GET_COUNTER(TIMER) < 30);

    // ----- 2. Input mode -----
    GPIO_InitStruct.Mode = GPIO_MODE_INPUT;
    GPIO_InitStruct.Pull = GPIO_PULLUP;
    HAL_GPIO_Init(PORT, &GPIO_InitStruct);

    // ----- 3. Wait for sensor response -----
    uint16_t timeout;

    // Wait for LOW
    timeout = 200;
    while (HAL_GPIO_ReadPin(PORT, PIN) != GPIO_PIN_RESET)
    {
        if (--timeout == 0) return 3;
        __HAL_TIM_SET_COUNTER(TIMER, 0);
        while (__HAL_TIM_GET_COUNTER(TIMER) < 1);  // 1 us delay
    }

    // Wait for HIGH
    timeout = 200;
    while (HAL_GPIO_ReadPin(PORT, PIN) != GPIO_PIN_SET)
    {
        if (--timeout == 0) return 4;
        __HAL_TIM_SET_COUNTER(TIMER, 0);
        while (__HAL_TIM_GET_COUNTER(TIMER) < 1);  // 1 us delay
    }

    // Wait for LOW again
    timeout = 200;
    while (HAL_GPIO_ReadPin(PORT, PIN) != GPIO_PIN_RESET)
    {
        if (--timeout == 0) return 5;
        __HAL_TIM_SET_COUNTER(TIMER, 0);
        while (__HAL_TIM_GET_COUNTER(TIMER) < 1);  // 1 us delay
    }

    // ----- 4. Read 40 bits -----
    for (int i = 0; i < 40; i++)
    {
        // Wait for HIGH (start of bit)
        timeout = 200;
        while (HAL_GPIO_ReadPin(PORT, PIN) != GPIO_PIN_SET)
        {
            if (--timeout == 0) return 6;
            __HAL_TIM_SET_COUNTER(TIMER, 0);
            while (__HAL_TIM_GET_COUNTER(TIMER) < 1);  // 1 us delay
        }

        // Sample midpoint (≈40 us)
        __HAL_TIM_SET_COUNTER(TIMER, 0);
        while (__HAL_TIM_GET_COUNTER(TIMER) < 40);

        data[i/8] <<= 1;
        if (HAL_GPIO_ReadPin(PORT, PIN) == GPIO_PIN_SET)
            data[i/8] |= 1;

        // Wait for LOW (end of bit)
        timeout = 200;
        while (HAL_GPIO_ReadPin(PORT, PIN) != GPIO_PIN_RESET)
        {
            if (--timeout == 0) return 7;
            __HAL_TIM_SET_COUNTER(TIMER, 0);
            while (__HAL_TIM_GET_COUNTER(TIMER) < 1);  // 1 us delay
        }
    }

    // ----- 5. Checksum -----
    if (data[4] != (uint8_t)(data[0] + data[1] + data[2] + data[3])) return 2;

    // ----- 6. Return float values -----
    *humidity    = (float)data[0] + ((float)data[1] / 10.0f);
    *temperature = (float)data[2] + ((float)data[3] / 10.0f);

    return 0;
}

/* ---------- Keypad ---------- */
/* Wiring (4x4 membrane keypad, pin 1 = leftmost):
 *   pin1 R1 -> PA7   pin2 R2 -> PA6   pin3 R3 -> PA5   pin4 R4 -> PA4
 *   pin5 C1 -> PA3   pin6 C2 -> PA2   pin7 C3 -> PA1   pin8 C4 -> PA0
 * Rows = push-pull outputs, columns = inputs with internal pull-down. */
#define KEY_ROW_ALL_PINS  (KEY_R1_Pin | KEY_R2_Pin | KEY_R3_Pin | KEY_R4_Pin)
#define KEY_SETTLE_US     30U   // let the column line discharge through the ~40k pull-down

static void Keypad_DelayUs(uint16_t us)
{
    /* TIM3 ticks at 1 MHz (8 MHz / (7+1)); wrap-safe 16-bit difference */
    uint16_t start = (uint16_t)__HAL_TIM_GET_COUNTER(&htim3);
    while ((uint16_t)((uint16_t)__HAL_TIM_GET_COUNTER(&htim3) - start) < us) { }
}

__attribute__((noinline)) static char Keypad_ScanOnce(void)
{
    static const char keymap[4][4] = {
        {'1', '2', '3', 'A'},
        {'4', '5', '6', 'B'},
        {'7', '8', '9', 'C'},
        {'*', '0', '#', 'D'}
    };
    static const uint16_t rowPins[4] = {KEY_R1_Pin, KEY_R2_Pin, KEY_R3_Pin, KEY_R4_Pin};
    static const uint16_t colPins[4] = {KEY_C1_Pin, KEY_C2_Pin, KEY_C3_Pin, KEY_C4_Pin};
    char key = 0;

    for (uint8_t r = 0; r < 4 && key == 0; r++)
    {
        HAL_GPIO_WritePin(GPIOA, KEY_ROW_ALL_PINS, GPIO_PIN_RESET);
        HAL_GPIO_WritePin(GPIOA, rowPins[r], GPIO_PIN_SET);
        Keypad_DelayUs(KEY_SETTLE_US);

        for (uint8_t c = 0; c < 4; c++)
        {
            if (HAL_GPIO_ReadPin(GPIOA, colPins[c]) == GPIO_PIN_SET)
            {
                key = keymap[r][c];   // first hit wins, later rows can't overwrite it
                break;
            }
        }
    }

    HAL_GPIO_WritePin(GPIOA, KEY_ROW_ALL_PINS, GPIO_PIN_RESET);
    return key;
}

char getPressedKey(void)
{
    char key = Keypad_ScanOnce();
    if (key == 0) return 0;

    // -------- DEBOUNCE: same key must still be read after 20 ms --------
    HAL_Delay(20);
    return (Keypad_ScanOnce() == key) ? key : 0;
}

/* ---------- Bluetooth / UART & Lid Control ---------- */
void SmartBin_UART_RxByteCallback(uint8_t byte)
{
    uint8_t next = (uint8_t)((uart_rx_head + 1U) % UART_RX_BUF_SIZE);
    if (next != uart_rx_tail)
    {
        uart_rx_ring[uart_rx_head] = byte;
        uart_rx_head = next;
    }
    uart_last_rx_tick = HAL_GetTick();
}

static void SmartBin_SendTelemetry(void)
{
    char tx_line[32];
    last_send = HAL_GetTick();
    int n = snprintf(tx_line, sizeof tx_line, "%d,%d,%d,%s\n",
                     level, (int)temp_c, (int)hum_pct,
                     lid_open ? "OPEN" : "CLOSED");
    if (n > 0)
    {
        HAL_UART_Transmit(&huart1, (uint8_t *)tx_line, (uint16_t)n, 100);
    }
}

static void SmartBin_MeasureLevel(void)
{
    HAL_Delay(25);   // let previous ultrasonic/servo echo die away
    float d = Ultrasonic_Read(LVL_TRIG_GPIO_Port, LVL_TRIG_Pin,
                              LVL_ECHO_GPIO_Port, LVL_ECHO_Pin);
    if (d <= 0.2f || d >= 120.0f)
    {
        HAL_Delay(15);
        d = Ultrasonic_Read(LVL_TRIG_GPIO_Port, LVL_TRIG_Pin,
                            LVL_ECHO_GPIO_Port, LVL_ECHO_Pin);
    }
    if (d > 0.2f && d < 120.0f)
    {
        if (d <= FULL_CM)
        {
            level = 100;
        }
        else if (d >= EMPTY_CM)
        {
            level = 0;
        }
        else
        {
            level = (int)(((EMPTY_CM - d) * 100.0f) / (EMPTY_CM - FULL_CM) + 0.5f);
            if (level < 0) level = 0;
            if (level > 100) level = 100;
        }
        bin_full = (level >= 90) ? 1U : 0U;
    }
}

static void SmartBin_RenderOLED(uint32_t now);

/* hold: 0 = auto-close, 1 = held by app, 2 = held by PIN */
static void SmartBin_OpenLid(uint8_t hold)
{
    hold_open = hold;
    ultrasonic_cooldown_until = 0;
    lid_close_anim_until = 0;
    bt_anim_until = 0;
    ad_preview_until = 0;
    if (!lid_open)
    {
        lid_open = 1;
        SmartBin_SendTelemetry();             // immediate confirmation for Android UI
        SmartBin_RenderOLED(HAL_GetTick());   // show it while the servo moves slowly
        Servo_GotoAngle(LID_OPEN_ANGLE);
        SmartBin_MeasureLevel();
    }
    last_activity_tick = last_seen = HAL_GetTick();   // count from fully open
    SmartBin_SendTelemetry();
}

/* Slowly closes an open lid and shows the result on the OLED */
static void SmartBin_CloseLid(void)
{
    hold_open = 0;
    lid_open = 0;
    lid_close_anim_start = HAL_GetTick();
    lid_close_anim_until = lid_close_anim_start + 1800U;
    SmartBin_SendTelemetry();                 // immediate confirmation for Android UI
    SmartBin_RenderOLED(lid_close_anim_start);
    Servo_GotoAngle(LID_CLOSE_ANGLE);
    last_activity_tick = HAL_GetTick();
    lid_close_anim_until = last_activity_tick + 1200U;
    SmartBin_MeasureLevel();
}

static void SmartBin_CloseLidImmediate(void)
{
    bt_anim_until = 0;
    ad_preview_until = 0;
    if (lid_open) SmartBin_CloseLid();
    last_activity_tick = HAL_GetTick();
    ultrasonic_cooldown_until = last_activity_tick + LID_RETRIGGER_MS;   // after the slow close
    SmartBin_SendTelemetry();
}

/* Keypad: 1111* opens lid and holds it open (no auto-close); 1111* again closes it.
 * Called several times per main-loop pass so short presses aren't missed
 * while the ultrasonic / OLED / DHT code is busy. */
__attribute__((noinline)) static void Keypad_Poll(void)
{
    char key = getPressedKey();
    if (key && key != last_key)
    {
        last_activity_tick = HAL_GetTick();
        key_shown = key;
        pin_result = 0;
        if (key == '*')       // '*' = ENTER
        {
            pin[pin_len] = '\0';
            if (strcmp(pin, PIN_CODE) == 0)
            {
                pin_result = 1;
                if (lid_open) SmartBin_CloseLidImmediate();
                else          SmartBin_OpenLid(2);   // stays open until PIN is typed again
            }
            else
            {
                pin_result = 2;
            }
            pin_len = 0;
        }
        else if (key == '#') pin_len = 0;   // '#' = clear
        else if (pin_len < 4) pin[pin_len++] = key;
        key_show_until = HAL_GetTick() + KEY_SHOW_MS;   // after lid moves, so it stays visible
    }
    last_key = key;
}

static uint8_t SmartBin_ParseTwoDigits(const char *p, uint8_t *out)
{
    if (p[0] < '0' || p[0] > '9' || p[1] < '0' || p[1] > '9') return 0;
    *out = (uint8_t)((p[0] - '0') * 10 + (p[1] - '0'));
    return 1;
}

static void SmartBin_ProcessUartCommand(const char *raw_cmd)
{
    /* Skip leading spaces */
    while (*raw_cmd == ' ' || *raw_cmd == '\t') raw_cmd++;
    if (*raw_cmd == '\0') return;

    uint32_t now = HAL_GetTick();

    /* Preserve spaces & case for custom AD:<text> upload */
    if ((raw_cmd[0] == 'A' || raw_cmd[0] == 'a') &&
        (raw_cmd[1] == 'D' || raw_cmd[1] == 'd') &&
        raw_cmd[2] == ':')
    {
        const char *src = raw_cmd + 3;
        while (*src == ' ' || *src == '\t') src++;
        size_t len = 0;
        while (src[len] != '\0' && len < AD_TEXT_MAX_LEN)
        {
            char ch = src[len];
            if (ch == '\r' || ch == '\n') break;
            if (ch >= 32 && ch <= 126)
            {
                ad_text[len] = ch;
                len++;
            }
            else
            {
                break;
            }
        }
        while (len > 0 && ad_text[len - 1] == ' ') len--;
        ad_text[len] = '\0';
        if (len == 0)
        {
            strcpy(ad_text, "KEEP CLEAN!");
        }
        bt_connected = 1;
        ad_preview_until = now + 3000U;
        last_activity_tick = now;
        return;
    }

    char norm[28];
    size_t j = 0;
    for (size_t i = 0; raw_cmd[i] != '\0' && j < sizeof(norm) - 1; i++)
    {
        char c = raw_cmd[i];
        if (c == ' ' || c == '\t' || c == '\r' || c == '\n') continue;
        if (c >= 'a' && c <= 'z') c = (char)(c - ('a' - 'A'));
        norm[j++] = c;
    }
    norm[j] = '\0';
    if (j == 0) return;

    if (strcmp(norm, "BT_CONN") == 0 || strcmp(norm, "HELLO") == 0)
    {
        bt_connected = 1;
        bt_anim_until = now + 2200U;
        last_activity_tick = now;
        SmartBin_SendTelemetry();
        return;
    }
    if (strcmp(norm, "BT_DISC") == 0)
    {
        bt_connected = 0;
        return;
    }
    if (strncmp(norm, "SYNC:", 5) == 0 && j >= 13 && norm[7] == ':' && norm[10] == ':')
    {
        uint8_t hh = 0, mm = 0, ss = 0;
        if (SmartBin_ParseTwoDigits(&norm[5], &hh) &&
            SmartBin_ParseTwoDigits(&norm[8], &mm) &&
            SmartBin_ParseTwoDigits(&norm[11], &ss) &&
            hh < 24 && mm < 60 && ss < 60)
        {
            clock_base_sec = (uint32_t)hh * 3600U + (uint32_t)mm * 60U + (uint32_t)ss;
            clock_base_tick = now;
            clock_synced = 1;
            bt_connected = 1;
        }
        return;
    }

    bt_connected = 1;
    last_activity_tick = now;

    if (strcmp(norm, "OPEN") == 0 ||
        strcmp(norm, "LID_OPEN") == 0 ||
        strcmp(norm, "LID:OPEN") == 0 ||
        strcmp(norm, "1") == 0)
    {
        SmartBin_OpenLid(1);
    }
    else if (strcmp(norm, "CLOSE") == 0 ||
             strcmp(norm, "CLOSED") == 0 ||
             strcmp(norm, "LID_CLOSE") == 0 ||
             strcmp(norm, "LID_CLOSED") == 0 ||
             strcmp(norm, "LID:CLOSE") == 0 ||
             strcmp(norm, "LID:CLOSED") == 0 ||
             strcmp(norm, "0") == 0)
    {
        SmartBin_CloseLidImmediate();
    }
}

/* ---------- Dynamic OLED Animations (128x64 SSD1306) ---------- */
static void OLED_DrawBluetoothIcon(uint16_t cx, uint16_t cy, uint8_t connected, uint32_t frame)
{
    if (connected)
    {
        SSD1306_DrawLine(cx, cy - 4, cx, cy + 4, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx, cy - 4, cx + 3, cy - 2, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx + 3, cy - 2, cx - 2, cy + 2, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx, cy + 4, cx + 3, cy + 2, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx + 3, cy + 2, cx - 2, cy - 2, SSD1306_COLOR_WHITE);
    }
    else if ((frame % 6U) < 3U)
    {
        SSD1306_DrawCircle((int16_t)cx, (int16_t)cy, 2, SSD1306_COLOR_WHITE);
    }
}

static void OLED_DrawTopBar(uint32_t frame)
{
    char buf[16];
    snprintf(buf, sizeof buf, "T:%dC", (int)temp_c);
    SSD1306_GotoXY(0, 1);
    SSD1306_Puts(buf, &Font_7x10, SSD1306_COLOR_WHITE);

    snprintf(buf, sizeof buf, "H:%d%%", (int)hum_pct);
    SSD1306_GotoXY(40, 1);
    SSD1306_Puts(buf, &Font_7x10, SSD1306_COLOR_WHITE);

    if (level >= 90)
    {
        if ((frame % 4U) < 2U)
        {
            SSD1306_DrawFilledRectangle(81, 0, 31, 10, SSD1306_COLOR_WHITE);
            SSD1306_GotoXY(83, 1);
            SSD1306_Puts("FULL", &Font_7x10, SSD1306_COLOR_BLACK);
        }
        else
        {
            SSD1306_GotoXY(83, 1);
            SSD1306_Puts("FULL", &Font_7x10, SSD1306_COLOR_WHITE);
        }
    }
    else
    {
        snprintf(buf, sizeof buf, "%d%%", level);
        SSD1306_GotoXY(84, 1);
        SSD1306_Puts(buf, &Font_7x10, SSD1306_COLOR_WHITE);
    }

    OLED_DrawBluetoothIcon(121, 5, bt_connected, frame);
    SSD1306_DrawLine(0, 12, 127, 12, SSD1306_COLOR_WHITE);
}

static void OLED_DrawBinGraphic(uint16_t bx, uint16_t by, uint8_t lid_step, int fill_pct, uint32_t frame)
{
    /* Bin body: (bx, by) .. (bx+26, by+30) */
    SSD1306_DrawRectangle(bx, by, 26, 30, SSD1306_COLOR_WHITE);
    SSD1306_DrawFilledRectangle(bx - 2, by - 1, 30, 2, SSD1306_COLOR_WHITE);

    /* Animated fill level inside bin */
    int clamped = fill_pct;
    if (clamped < 0) clamped = 0;
    if (clamped > 100) clamped = 100;
    uint16_t fh = (uint16_t)((clamped * 24) / 100);
    if (fh > 0)
    {
        uint16_t top_y = by + 28 - fh;
        SSD1306_DrawFilledRectangle(bx + 3, top_y, 20, fh, SSD1306_COLOR_WHITE);
        /* Subtle animated ripple pixel along the fill surface */
        uint16_t wave_x = bx + 4 + (uint16_t)((frame * 4U) % 16U);
        SSD1306_DrawPixel(wave_x, top_y, SSD1306_COLOR_BLACK);
        SSD1306_DrawPixel(wave_x + 1, top_y, SSD1306_COLOR_BLACK);
    }

    /* Hinged animated lid pivoted at (bx - 2, by - 3) */
    uint16_t px = bx - 2;
    uint16_t py = by - 3;
    uint16_t ex = bx + 28;
    uint16_t ey = by - 3;
    if (lid_step == 1)      { ex = bx + 27; ey = by - 9;  }
    else if (lid_step == 2) { ex = bx + 23; ey = by - 14; }
    else if (lid_step >= 3) { ex = bx + 18; ey = by - 16; }

    SSD1306_DrawLine(px, py, ex, ey, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(px, py - 1, ex, ey - 1, SSD1306_COLOR_WHITE);
    /* Lid handle when closed */
    if (lid_step == 0)
    {
        SSD1306_DrawFilledRectangle(bx + 10, py - 3, 6, 2, SSD1306_COLOR_WHITE);
    }
    /* Hinge pin */
    SSD1306_DrawFilledCircle((int16_t)px, (int16_t)(py + 1), 2, SSD1306_COLOR_WHITE);
}

static void OLED_DrawBluetoothAnim(uint32_t frame)
{
    uint16_t cx = 28;
    uint16_t cy = 39;
    /* Large Bluetooth emblem */
    SSD1306_DrawLine(cx, cy - 11, cx, cy + 11, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx, cy - 11, cx + 7, cy - 5, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx + 7, cy - 5, cx - 6, cy + 5, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx, cy + 11, cx + 7, cy + 5, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx + 7, cy + 5, cx - 6, cy - 5, SSD1306_COLOR_WHITE);

    /* Expanding radio rings */
    uint16_t r = (uint16_t)(12U + (frame % 3U) * 4U);
    SSD1306_DrawCircle((int16_t)cx, (int16_t)cy, (int16_t)r, SSD1306_COLOR_WHITE);
    if (r >= 16U)
    {
        SSD1306_DrawCircle((int16_t)cx, (int16_t)cy, (int16_t)(r - 5U), SSD1306_COLOR_WHITE);
    }

    SSD1306_GotoXY(58, 18);
    SSD1306_Puts("BT", &Font_11x18, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(58, 39);
    SSD1306_Puts("CONNECTED", &Font_7x10, SSD1306_COLOR_WHITE);

    for (uint16_t i = 0; i < 4U; i++)
    {
        if (i <= (frame % 4U))
            SSD1306_DrawFilledCircle((int16_t)(62 + i * 10), 56, 2, SSD1306_COLOR_WHITE);
        else
            SSD1306_DrawCircle((int16_t)(62 + i * 10), 56, 2, SSD1306_COLOR_WHITE);
    }
}

static void OLED_DrawLidOpenAnim(uint32_t frame)
{
    uint8_t lid_step = ((frame % 6U) < 3U) ? 3U : 2U;
    OLED_DrawBinGraphic(14, 31, lid_step, level, frame);

    /* Animated upward motion chevrons */
    uint16_t ay = (uint16_t)(21 - (frame % 3U) * 2U);
    SSD1306_DrawLine(25, ay + 3, 28, ay, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(28, ay, 31, ay + 3, SSD1306_COLOR_WHITE);

    SSD1306_GotoXY(54, 17);
    SSD1306_Puts("LID", &Font_7x10, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 29);
    SSD1306_Puts("OPEN", &Font_11x18, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 51);
    SSD1306_Puts((hold_open == 2) ? "PIN HOLD" : hold_open ? "APP HOLD" : "AUTO 5s", &Font_7x10, SSD1306_COLOR_WHITE);
}

static void OLED_DrawLidCloseAnim(uint32_t frame, uint32_t now)
{
    uint32_t el = now - lid_close_anim_start;
    uint8_t lid_step = (el < 220U) ? 2U : (el < 440U) ? 1U : 0U;
    OLED_DrawBinGraphic(14, 31, lid_step, level, frame);

    if (lid_step == 0U && (frame % 2U) == 0U)
    {
        /* Small closing pulse arrow pointing down onto lid */
        SSD1306_DrawLine(24, 18, 27, 21, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(30, 18, 27, 21, SSD1306_COLOR_WHITE);
    }

    SSD1306_GotoXY(54, 17);
    SSD1306_Puts("LID", &Font_7x10, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 29);
    SSD1306_Puts("CLOSED", &Font_11x18, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 51);
    SSD1306_Puts("SEALED", &Font_7x10, SSD1306_COLOR_WHITE);
}

static void OLED_DrawFullAnim(uint32_t frame)
{
    char buf[16];
    /* Overflowing bin lid jitter */
    uint8_t jitter = ((frame % 4U) < 2U) ? 1U : 0U;
    OLED_DrawBinGraphic(12, 31, jitter, 100, frame);

    /* Flashing exclamation badge above bin */
    if ((frame % 2U) == 0U)
    {
        SSD1306_DrawLine(25, 16, 25, 21, SSD1306_COLOR_WHITE);
        SSD1306_DrawPixel(25, 23, SSD1306_COLOR_WHITE);
    }

    if ((frame % 4U) < 2U)
    {
        SSD1306_DrawFilledRectangle(52, 18, 70, 21, SSD1306_COLOR_WHITE);
        SSD1306_GotoXY(60, 20);
        SSD1306_Puts("FULL!", &Font_11x18, SSD1306_COLOR_BLACK);
    }
    else
    {
        SSD1306_DrawRectangle(52, 18, 70, 21, SSD1306_COLOR_WHITE);
        SSD1306_GotoXY(60, 20);
        SSD1306_Puts("FULL!", &Font_11x18, SSD1306_COLOR_WHITE);
    }

    if ((frame % 8U) < 4U)
    {
        SSD1306_GotoXY(52, 43);
        SSD1306_Puts("EMPTY ME!", &Font_7x10, SSD1306_COLOR_WHITE);
    }
    else
    {
        snprintf(buf, sizeof buf, "LVL:%d%%", level);
        SSD1306_GotoXY(52, 43);
        SSD1306_Puts(buf, &Font_7x10, SSD1306_COLOR_WHITE);
    }
    SSD1306_GotoXY(52, 54);
    SSD1306_Puts("PIN 1111*", &Font_7x10, SSD1306_COLOR_WHITE);
}

static void OLED_DrawEmojiUseMeAnim(uint32_t frame)
{
    int16_t cx = 29;
    int16_t cy = 39;
    uint32_t m = frame % 16U;

    /* Friendly face circle */
    SSD1306_DrawCircle(cx, cy, 18, SSD1306_COLOR_WHITE);

    /* Animated eyes: glance, blink, wink */
    if (m == 10U || m == 11U)
    {
        SSD1306_DrawLine(cx - 9, cy - 5, cx - 4, cy - 5, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx + 4, cy - 5, cx + 9, cy - 5, SSD1306_COLOR_WHITE);
    }
    else if (m >= 13U)
    {
        SSD1306_DrawLine(cx - 9, cy - 4, cx - 6, cy - 6, SSD1306_COLOR_WHITE);
        SSD1306_DrawLine(cx - 6, cy - 6, cx - 3, cy - 4, SSD1306_COLOR_WHITE);
        SSD1306_DrawFilledCircle(cx + 6, cy - 5, 3, SSD1306_COLOR_WHITE);
    }
    else
    {
        int16_t dx = ((m % 6U) < 2U) ? -1 : ((m % 6U) < 4U) ? 0 : 1;
        SSD1306_DrawFilledCircle(cx - 6, cy - 5, 3, SSD1306_COLOR_WHITE);
        SSD1306_DrawFilledCircle(cx + 6, cy - 5, 3, SSD1306_COLOR_WHITE);
        SSD1306_DrawPixel(cx - 6 + dx, cy - 5, SSD1306_COLOR_BLACK);
        SSD1306_DrawPixel(cx + 6 + dx, cy - 5, SSD1306_COLOR_BLACK);
    }

    /* Animated smiling mouth */
    SSD1306_DrawLine(cx - 7, cy + 4, cx - 4, cy + 7, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx - 4, cy + 7, cx + 4, cy + 7, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(cx + 4, cy + 7, cx + 7, cy + 4, SSD1306_COLOR_WHITE);
    if (m >= 13U)
    {
        SSD1306_DrawLine(cx - 5, cy + 4, cx + 5, cy + 4, SSD1306_COLOR_WHITE);
    }

    /* Bouncing "USE ME" prompt on right */
    uint16_t y_off = ((frame % 4U) < 2U) ? 20U : 22U;
    SSD1306_GotoXY(55, y_off);
    SSD1306_Puts("USE ME", &Font_11x18, SSD1306_COLOR_WHITE);

    SSD1306_GotoXY(55, 47);
    SSD1306_Puts("TRASH HERE", &Font_7x10, SSD1306_COLOR_WHITE);
}

static void OLED_DrawWaveHandAnim(uint32_t frame)
{
    /* Animated hand & sensor wave graphic on left */
    int16_t tilt = (int16_t)((frame % 4U) < 2U ? -3 : 3);
    uint16_t hx = (uint16_t)(25 + tilt);
    SSD1306_DrawFilledRectangle(hx - 5, 36, 10, 14, SSD1306_COLOR_WHITE); /* palm */
    SSD1306_DrawLine(hx - 5, 36, hx - 6, 27, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(hx - 2, 36, hx - 2, 24, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(hx + 2, 36, hx + 2, 25, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(hx + 5, 36, hx + 6, 28, SSD1306_COLOR_WHITE);
    SSD1306_DrawLine(hx - 5, 44, hx - 9, 39, SSD1306_COLOR_WHITE);

    /* Sensor radar arcs on left/right of hand */
    uint16_t r = (uint16_t)(12U + (frame % 3U) * 4U);
    SSD1306_DrawCircle(25, 37, (int16_t)r, SSD1306_COLOR_WHITE);

    SSD1306_GotoXY(54, 19);
    SSD1306_Puts("WAVE", &Font_11x18, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 38);
    SSD1306_Puts("HAND!", &Font_11x18, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(54, 54);
    SSD1306_Puts("TO OPEN", &Font_7x10, SSD1306_COLOR_WHITE);
}

static void OLED_DrawClockDigit(uint16_t x, uint16_t y, uint8_t digit)
{
    static const uint8_t seg7[10] = {
        0x3F, 0x06, 0x5B, 0x4F, 0x66, 0x6D, 0x7D, 0x07, 0x7F, 0x6F
    };
    uint8_t mask = (digit < 10U) ? seg7[digit] : 0U;
    if (mask & 0x01U) SSD1306_DrawFilledRectangle(x + 2, y,      10, 2, SSD1306_COLOR_WHITE);
    if (mask & 0x02U) SSD1306_DrawFilledRectangle(x + 12, y + 2,  2, 8, SSD1306_COLOR_WHITE);
    if (mask & 0x04U) SSD1306_DrawFilledRectangle(x + 12, y + 13, 2, 8, SSD1306_COLOR_WHITE);
    if (mask & 0x08U) SSD1306_DrawFilledRectangle(x + 2, y + 21, 10, 2, SSD1306_COLOR_WHITE);
    if (mask & 0x10U) SSD1306_DrawFilledRectangle(x,     y + 13,  2, 8, SSD1306_COLOR_WHITE);
    if (mask & 0x20U) SSD1306_DrawFilledRectangle(x,     y + 2,   2, 8, SSD1306_COLOR_WHITE);
    if (mask & 0x40U) SSD1306_DrawFilledRectangle(x + 2, y + 10, 10, 2, SSD1306_COLOR_WHITE);
}

static void OLED_DrawDigitalClock(uint32_t frame, uint32_t now)
{
    uint32_t total_sec = (clock_base_sec + ((now - clock_base_tick) / 1000U)) % 86400U;
    uint8_t hh24 = (uint8_t)(total_sec / 3600U);
    uint8_t mm = (uint8_t)((total_sec % 3600U) / 60U);
    uint8_t ss = (uint8_t)(total_sec % 60U);
    uint8_t colon_on = (uint8_t)(((now / 500U) % 2U) == 0U);
    uint8_t disp_hh = hh24;
    const char *ampm = "";
    if (clock_synced)
    {
        ampm = (hh24 >= 12U) ? "PM" : "AM";
        disp_hh = hh24 % 12U;
        if (disp_hh == 0U) disp_hh = 12U;
    }

    OLED_DrawClockDigit(6,  20, (uint8_t)(disp_hh / 10U));
    OLED_DrawClockDigit(24, 20, (uint8_t)(disp_hh % 10U));

    if (colon_on)
    {
        SSD1306_DrawFilledRectangle(42, 26, 2, 2, SSD1306_COLOR_WHITE);
        SSD1306_DrawFilledRectangle(42, 35, 2, 2, SSD1306_COLOR_WHITE);
    }

    OLED_DrawClockDigit(49, 20, (uint8_t)(mm / 10U));
    OLED_DrawClockDigit(67, 20, (uint8_t)(mm % 10U));

    char sec_buf[6];
    sec_buf[0] = ':';
    sec_buf[1] = (char)('0' + (ss / 10U));
    sec_buf[2] = (char)('0' + (ss % 10U));
    sec_buf[3] = '\0';
    SSD1306_GotoXY(88, 19);
    SSD1306_Puts(sec_buf, &Font_11x18, SSD1306_COLOR_WHITE);

    if (clock_synced)
    {
        SSD1306_GotoXY(96, 39);
        SSD1306_Puts((char *)ampm, &Font_7x10, SSD1306_COLOR_WHITE);
    }

    SSD1306_GotoXY(4, 52);
    SSD1306_Puts(clock_synced ? "REAL TIME CLK" : "TIME (NO SYNC)", &Font_7x10, SSD1306_COLOR_WHITE);

    int16_t mx = 117;
    int16_t my = 56;
    SSD1306_DrawCircle(mx, my, 5, SSD1306_COLOR_WHITE);
    if ((frame % 8U) != 7U)
    {
        SSD1306_DrawPixel(mx - 2, my - 1, SSD1306_COLOR_WHITE);
        SSD1306_DrawPixel(mx + 2, my - 1, SSD1306_COLOR_WHITE);
    }
    SSD1306_DrawLine(mx - 2, my + 2, mx + 2, my + 2, SSD1306_COLOR_WHITE);
}

static void OLED_DrawAdAnim(uint32_t frame, uint32_t now)
{
    /* Animated header pill */
    SSD1306_DrawFilledRectangle(4, 15, 22, 11, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(7, 16);
    SSD1306_Puts("AD", &Font_7x10, SSD1306_COLOR_BLACK);

    SSD1306_GotoXY(32, 16);
    SSD1306_Puts("SMARTBIN INFO", &Font_7x10, SSD1306_COLOR_WHITE);

    /* Animated marquee or centered billboard text in Font_11x18 */
    size_t len = strlen(ad_text);
    if (len <= 11U)
    {
        uint16_t x_pos = (uint16_t)((128U - len * 11U) / 2U);
        uint16_t y_pos = ((frame % 4U) < 2U) ? 31U : 32U;
        SSD1306_GotoXY(x_pos, y_pos);
        SSD1306_Puts(ad_text, &Font_11x18, SSD1306_COLOR_WHITE);
    }
    else
    {
        int32_t total_w = (int32_t)len * 11;
        int32_t span = total_w + 128;
        int32_t offset = (int32_t)((now / 55U) % (uint32_t)span);
        int32_t start_x = 128 - offset;
        for (size_t i = 0; i < len; i++)
        {
            int32_t cx = start_x + (int32_t)i * 11;
            if (cx >= 0 && cx <= 116)
            {
                SSD1306_GotoXY((uint16_t)cx, 31);
                SSD1306_Putc(ad_text[i], &Font_11x18, SSD1306_COLOR_WHITE);
            }
        }
    }

    /* Animated bottom sparkle bar */
    uint16_t dot_x = (uint16_t)(4U + ((frame * 12U) % 116U));
    SSD1306_DrawLine(0, 56, 127, 56, SSD1306_COLOR_WHITE);
    SSD1306_DrawFilledRectangle(dot_x, 54, 10, 4, SSD1306_COLOR_WHITE);
}

static void OLED_DrawActiveReady(uint32_t frame)
{
    char buf[16];
    OLED_DrawBinGraphic(14, 31, 0, level, frame);

    SSD1306_GotoXY(54, 17);
    SSD1306_Puts("LEVEL", &Font_7x10, SSD1306_COLOR_WHITE);

    snprintf(buf, sizeof buf, "%d%%", level);
    SSD1306_GotoXY(54, 29);
    SSD1306_Puts(buf, &Font_11x18, SSD1306_COLOR_WHITE);

    SSD1306_GotoXY(54, 51);
    SSD1306_Puts("USE ME!", &Font_7x10, SSD1306_COLOR_WHITE);
}

/* Keypad screen: big pressed key + masked PIN progress, or the PIN result after '*' */
static void OLED_DrawKeypad(void)
{
    char buf[12] = "KEY: ";
    buf[5] = key_shown;
    buf[6] = '\0';

    SSD1306_GotoXY(4, 17);
    SSD1306_Puts("KEYPAD", &Font_7x10, SSD1306_COLOR_WHITE);
    SSD1306_GotoXY(4, 29);
    SSD1306_Puts(buf, &Font_11x18, SSD1306_COLOR_WHITE);

    const char *msg;
    if (pin_result == 1)      msg = lid_open ? "PIN OK: OPEN" : "PIN OK: CLOSE";
    else if (pin_result == 2) msg = "WRONG PIN!";
    else
    {
        /* "PIN: **__" -> one star per digit typed so far */
        memcpy(buf, "PIN: ____", 10);
        for (uint8_t i = 0; i < pin_len; i++) buf[5 + i] = '*';
        msg = buf;
    }
    SSD1306_GotoXY(4, 51);
    SSD1306_Puts((char *)msg, &Font_7x10, SSD1306_COLOR_WHITE);
}

static void SmartBin_RenderOLED(uint32_t now)
{
    uint32_t frame = now / 180U;

    SSD1306_Fill(SSD1306_COLOR_BLACK);
    OLED_DrawTopBar(frame);

    if ((int32_t)(key_show_until - now) > 0)
    {
        OLED_DrawKeypad();
    }
    else if ((int32_t)(bt_anim_until - now) > 0)
    {
        OLED_DrawBluetoothAnim(frame);
    }
    else if (lid_open)
    {
        OLED_DrawLidOpenAnim(frame);
    }
    else if ((int32_t)(lid_close_anim_until - now) > 0)
    {
        OLED_DrawLidCloseAnim(frame, now);
    }
    else if ((int32_t)(ad_preview_until - now) > 0)
    {
        OLED_DrawAdAnim(frame, now);
    }
    else if (bin_full)
    {
        OLED_DrawFullAnim(frame);
    }
    else if ((now - last_activity_tick) >= IDLE_DELAY_MS)
    {
        /* Exact Idle Sequence: USE ME -> WAVE HAND -> DIGITAL CLOCK -> AD CONTENT */
        uint32_t idle_elapsed = now - (last_activity_tick + IDLE_DELAY_MS);
        uint32_t slot = (idle_elapsed / 3500U) % 4U;
        if (slot == 0U)
        {
            OLED_DrawEmojiUseMeAnim(frame);
        }
        else if (slot == 1U)
        {
            OLED_DrawWaveHandAnim(frame);
        }
        else if (slot == 2U)
        {
            OLED_DrawDigitalClock(frame, now);
        }
        else
        {
            OLED_DrawAdAnim(frame, now);
        }
    }
    else
    {
        OLED_DrawActiveReady(frame);
    }

    SSD1306_UpdateScreen();
}

static void SmartBin_PollUartCommands(void)
{
    while (uart_rx_tail != uart_rx_head)
    {
        uint8_t b = uart_rx_ring[uart_rx_tail];
        uart_rx_tail = (uint8_t)((uart_rx_tail + 1U) % UART_RX_BUF_SIZE);

        if (b == '\n' || b == '\r')
        {
            if (uart_cmd_len > 0)
            {
                uart_cmd_buf[uart_cmd_len] = '\0';
                SmartBin_ProcessUartCommand(uart_cmd_buf);
                uart_cmd_len = 0;
            }
        }
        else if (uart_cmd_len < sizeof(uart_cmd_buf) - 1)
        {
            uart_cmd_buf[uart_cmd_len++] = (char)b;
        }
        else
        {
            uart_cmd_len = 0;
        }
    }

    // Flush unterminated commands after 80ms idle
    if (uart_cmd_len > 0 && (HAL_GetTick() - uart_last_rx_tick > 80U))
    {
        uart_cmd_buf[uart_cmd_len] = '\0';
        SmartBin_ProcessUartCommand(uart_cmd_buf);
        uart_cmd_len = 0;
    }
}

/* USER CODE END 0 */

/**
  * @brief  The application entry point.
  * @retval int
  */
int main(void)
{

  /* USER CODE BEGIN 1 */

  /* USER CODE END 1 */

  /* MCU Configuration--------------------------------------------------------*/

  /* Reset of all peripherals, Initializes the Flash interface and the Systick. */
  HAL_Init();

  /* USER CODE BEGIN Init */

  /* USER CODE END Init */

  /* Configure the system clock */
  SystemClock_Config();

  /* USER CODE BEGIN SysInit */

  /* USER CODE END SysInit */

  /* Initialize all configured peripherals */
  MX_GPIO_Init();
  MX_I2C1_Init();
  MX_TIM1_Init();
  MX_TIM3_Init();
  MX_USART1_UART_Init();
  /* USER CODE BEGIN 2 */
	
	
	
  HAL_TIM_Base_Start(&htim3);          // microsecond timer
  Servo_GotoAngle(LID_CLOSE_ANGLE);

  __HAL_UART_CLEAR_OREFLAG(&huart1);
  __HAL_UART_ENABLE_IT(&huart1, UART_IT_RXNE);

  SSD1306_Init();
  SSD1306_Fill(SSD1306_COLOR_BLACK);
  SSD1306_GotoXY(14, 18);
  SSD1306_Puts("Smart Bin", &Font_11x18, SSD1306_COLOR_WHITE);
  SSD1306_GotoXY(26, 42);
  SSD1306_Puts("READY...", &Font_7x10, SSD1306_COLOR_WHITE);
  SSD1306_UpdateScreen();
  HAL_Delay(1200);

  last_activity_tick = HAL_GetTick();
  clock_base_tick = last_activity_tick;

  /* USER CODE END 2 */

  /* Infinite loop */
  /* USER CODE BEGIN WHILE */
  while (1)
  {
    /* USER CODE END WHILE */

    /* USER CODE BEGIN 3 */
    /* 0. Bluetooth UART Commands ("OPEN" / "CLOSE" from Android app) */
    SmartBin_PollUartCommands();

    /* 1. Keypad: 1111* opens lid and holds it open; 1111* again closes it */
    Keypad_Poll();

    /* 2. Lid: Ultrasonic hand trigger (locked when bin_full; use PIN 1111* to empty!) */
    float hand = Ultrasonic_Read(LID_TRIG_GPIO_Port, LID_TRIG_Pin,
                                 LID_ECHO_GPIO_Port, LID_ECHO_Pin);
    Keypad_Poll();
    uint32_t now = HAL_GetTick();
    uint8_t hand_near = ((int32_t)(now - ultrasonic_cooldown_until) >= 0) &&
                        (hand >= 2.0f && hand < HAND_DISTANCE_CM);
    if (hand_near && !bin_full)
    {
      last_activity_tick = now;
      if (!lid_open)
      {
        SmartBin_OpenLid(0);
      }
      else
      {
        last_seen = now;
      }
    }
    else if (lid_open && !hold_open && (now - last_seen > LID_AUTO_CLOSE_MS))
    {
      SmartBin_CloseLid();
      SmartBin_SendTelemetry();
    }

    /* 3. Level: measured continuously (both open & closed) for 25 cm bin (1 in = 100% FULL) */
    SmartBin_MeasureLevel();
    Keypad_Poll();

    /* 4. DHT11 is a slow sensor: read it every 2 seconds */
    if (HAL_GetTick() - last_dht >= 2000)
    {
      last_dht = HAL_GetTick();
      DHT11_Read_Float(&hum_pct, &temp_c);   // old values stay if it fails
      Keypad_Poll();
    }

    /* 5. OLED: dynamic animations (top Temp/Humidity + BT/Lid/Full/Emoji/Clock) */
    SmartBin_RenderOLED(HAL_GetTick());
    Keypad_Poll();

    /* 6. Send "level,temp,humidity,OPEN/CLOSED" to the Android app every 300 ms */
    if (HAL_GetTick() - last_send >= 300)
    {
      SmartBin_SendTelemetry();
    }

    HAL_Delay(10);
  }
  /* USER CODE END 3 */
}

/**
  * @brief System Clock Configuration
  * @retval None
  */
void SystemClock_Config(void)
{
  RCC_OscInitTypeDef RCC_OscInitStruct = {0};
  RCC_ClkInitTypeDef RCC_ClkInitStruct = {0};

  /** Initializes the RCC Oscillators according to the specified parameters
  * in the RCC_OscInitTypeDef structure.
  */
  RCC_OscInitStruct.OscillatorType = RCC_OSCILLATORTYPE_HSI;
  RCC_OscInitStruct.HSIState = RCC_HSI_ON;
  RCC_OscInitStruct.HSICalibrationValue = RCC_HSICALIBRATION_DEFAULT;
  RCC_OscInitStruct.PLL.PLLState = RCC_PLL_NONE;
  if (HAL_RCC_OscConfig(&RCC_OscInitStruct) != HAL_OK)
  {
    Error_Handler();
  }

  /** Initializes the CPU, AHB and APB buses clocks
  */
  RCC_ClkInitStruct.ClockType = RCC_CLOCKTYPE_HCLK|RCC_CLOCKTYPE_SYSCLK
                              |RCC_CLOCKTYPE_PCLK1|RCC_CLOCKTYPE_PCLK2;
  RCC_ClkInitStruct.SYSCLKSource = RCC_SYSCLKSOURCE_HSI;
  RCC_ClkInitStruct.AHBCLKDivider = RCC_SYSCLK_DIV1;
  RCC_ClkInitStruct.APB1CLKDivider = RCC_HCLK_DIV1;
  RCC_ClkInitStruct.APB2CLKDivider = RCC_HCLK_DIV1;

  if (HAL_RCC_ClockConfig(&RCC_ClkInitStruct, FLASH_LATENCY_0) != HAL_OK)
  {
    Error_Handler();
  }
}

/**
  * @brief I2C1 Initialization Function
  * @param None
  * @retval None
  */
static void MX_I2C1_Init(void)
{

  /* USER CODE BEGIN I2C1_Init 0 */

  /* USER CODE END I2C1_Init 0 */

  /* USER CODE BEGIN I2C1_Init 1 */

  /* USER CODE END I2C1_Init 1 */
  hi2c1.Instance = I2C1;
  hi2c1.Init.ClockSpeed = 400000;
  hi2c1.Init.DutyCycle = I2C_DUTYCYCLE_2;
  hi2c1.Init.OwnAddress1 = 0;
  hi2c1.Init.AddressingMode = I2C_ADDRESSINGMODE_7BIT;
  hi2c1.Init.DualAddressMode = I2C_DUALADDRESS_DISABLE;
  hi2c1.Init.OwnAddress2 = 0;
  hi2c1.Init.GeneralCallMode = I2C_GENERALCALL_DISABLE;
  hi2c1.Init.NoStretchMode = I2C_NOSTRETCH_DISABLE;
  if (HAL_I2C_Init(&hi2c1) != HAL_OK)
  {
    Error_Handler();
  }
  /* USER CODE BEGIN I2C1_Init 2 */

  /* USER CODE END I2C1_Init 2 */

}

/**
  * @brief TIM1 Initialization Function
  * @param None
  * @retval None
  */
static void MX_TIM1_Init(void)
{

  /* USER CODE BEGIN TIM1_Init 0 */

  /* USER CODE END TIM1_Init 0 */

  TIM_ClockConfigTypeDef sClockSourceConfig = {0};
  TIM_MasterConfigTypeDef sMasterConfig = {0};
  TIM_OC_InitTypeDef sConfigOC = {0};
  TIM_BreakDeadTimeConfigTypeDef sBreakDeadTimeConfig = {0};

  /* USER CODE BEGIN TIM1_Init 1 */

  /* USER CODE END TIM1_Init 1 */
  htim1.Instance = TIM1;
  htim1.Init.Prescaler = 7;
  htim1.Init.CounterMode = TIM_COUNTERMODE_UP;
  htim1.Init.Period = 19999;
  htim1.Init.ClockDivision = TIM_CLOCKDIVISION_DIV1;
  htim1.Init.RepetitionCounter = 0;
  htim1.Init.AutoReloadPreload = TIM_AUTORELOAD_PRELOAD_DISABLE;
  if (HAL_TIM_Base_Init(&htim1) != HAL_OK)
  {
    Error_Handler();
  }
  sClockSourceConfig.ClockSource = TIM_CLOCKSOURCE_INTERNAL;
  if (HAL_TIM_ConfigClockSource(&htim1, &sClockSourceConfig) != HAL_OK)
  {
    Error_Handler();
  }
  if (HAL_TIM_PWM_Init(&htim1) != HAL_OK)
  {
    Error_Handler();
  }
  sMasterConfig.MasterOutputTrigger = TIM_TRGO_RESET;
  sMasterConfig.MasterSlaveMode = TIM_MASTERSLAVEMODE_DISABLE;
  if (HAL_TIMEx_MasterConfigSynchronization(&htim1, &sMasterConfig) != HAL_OK)
  {
    Error_Handler();
  }
  sConfigOC.OCMode = TIM_OCMODE_PWM1;
  sConfigOC.Pulse = 0;
  sConfigOC.OCPolarity = TIM_OCPOLARITY_HIGH;
  sConfigOC.OCNPolarity = TIM_OCNPOLARITY_HIGH;
  sConfigOC.OCFastMode = TIM_OCFAST_DISABLE;
  sConfigOC.OCIdleState = TIM_OCIDLESTATE_RESET;
  sConfigOC.OCNIdleState = TIM_OCNIDLESTATE_RESET;
  if (HAL_TIM_PWM_ConfigChannel(&htim1, &sConfigOC, TIM_CHANNEL_1) != HAL_OK)
  {
    Error_Handler();
  }
  sBreakDeadTimeConfig.OffStateRunMode = TIM_OSSR_DISABLE;
  sBreakDeadTimeConfig.OffStateIDLEMode = TIM_OSSI_DISABLE;
  sBreakDeadTimeConfig.LockLevel = TIM_LOCKLEVEL_OFF;
  sBreakDeadTimeConfig.DeadTime = 0;
  sBreakDeadTimeConfig.BreakState = TIM_BREAK_DISABLE;
  sBreakDeadTimeConfig.BreakPolarity = TIM_BREAKPOLARITY_HIGH;
  sBreakDeadTimeConfig.AutomaticOutput = TIM_AUTOMATICOUTPUT_DISABLE;
  if (HAL_TIMEx_ConfigBreakDeadTime(&htim1, &sBreakDeadTimeConfig) != HAL_OK)
  {
    Error_Handler();
  }
  /* USER CODE BEGIN TIM1_Init 2 */

  /* USER CODE END TIM1_Init 2 */
  HAL_TIM_MspPostInit(&htim1);

}

/**
  * @brief TIM3 Initialization Function
  * @param None
  * @retval None
  */
static void MX_TIM3_Init(void)
{

  /* USER CODE BEGIN TIM3_Init 0 */

  /* USER CODE END TIM3_Init 0 */

  TIM_ClockConfigTypeDef sClockSourceConfig = {0};
  TIM_MasterConfigTypeDef sMasterConfig = {0};

  /* USER CODE BEGIN TIM3_Init 1 */

  /* USER CODE END TIM3_Init 1 */
  htim3.Instance = TIM3;
  htim3.Init.Prescaler = 7;
  htim3.Init.CounterMode = TIM_COUNTERMODE_UP;
  htim3.Init.Period = 65535;
  htim3.Init.ClockDivision = TIM_CLOCKDIVISION_DIV1;
  htim3.Init.AutoReloadPreload = TIM_AUTORELOAD_PRELOAD_DISABLE;
  if (HAL_TIM_Base_Init(&htim3) != HAL_OK)
  {
    Error_Handler();
  }
  sClockSourceConfig.ClockSource = TIM_CLOCKSOURCE_INTERNAL;
  if (HAL_TIM_ConfigClockSource(&htim3, &sClockSourceConfig) != HAL_OK)
  {
    Error_Handler();
  }
  sMasterConfig.MasterOutputTrigger = TIM_TRGO_RESET;
  sMasterConfig.MasterSlaveMode = TIM_MASTERSLAVEMODE_DISABLE;
  if (HAL_TIMEx_MasterConfigSynchronization(&htim3, &sMasterConfig) != HAL_OK)
  {
    Error_Handler();
  }
  /* USER CODE BEGIN TIM3_Init 2 */

  /* USER CODE END TIM3_Init 2 */

}

/**
  * @brief USART1 Initialization Function
  * @param None
  * @retval None
  */
static void MX_USART1_UART_Init(void)
{

  /* USER CODE BEGIN USART1_Init 0 */

  /* USER CODE END USART1_Init 0 */

  /* USER CODE BEGIN USART1_Init 1 */

  /* USER CODE END USART1_Init 1 */
  huart1.Instance = USART1;
  huart1.Init.BaudRate = 9600;
  huart1.Init.WordLength = UART_WORDLENGTH_8B;
  huart1.Init.StopBits = UART_STOPBITS_1;
  huart1.Init.Parity = UART_PARITY_NONE;
  huart1.Init.Mode = UART_MODE_TX_RX;
  huart1.Init.HwFlowCtl = UART_HWCONTROL_NONE;
  huart1.Init.OverSampling = UART_OVERSAMPLING_16;
  if (HAL_UART_Init(&huart1) != HAL_OK)
  {
    Error_Handler();
  }
  /* USER CODE BEGIN USART1_Init 2 */

  /* USER CODE END USART1_Init 2 */

}

/**
  * @brief GPIO Initialization Function
  * @param None
  * @retval None
  */
static void MX_GPIO_Init(void)
{
  GPIO_InitTypeDef GPIO_InitStruct = {0};
  /* USER CODE BEGIN MX_GPIO_Init_1 */

  /* USER CODE END MX_GPIO_Init_1 */

  /* GPIO Ports Clock Enable */
  __HAL_RCC_GPIOA_CLK_ENABLE();
  __HAL_RCC_GPIOB_CLK_ENABLE();

  /*Configure GPIO pin Output Level */
  HAL_GPIO_WritePin(GPIOA, KEY_R4_Pin|KEY_R3_Pin|KEY_R2_Pin|KEY_R1_Pin, GPIO_PIN_RESET);

  /*Configure GPIO pin Output Level */
  HAL_GPIO_WritePin(GPIOB, DHT_Pin|LID_TRIG_Pin|LVL_TRIG_Pin, GPIO_PIN_RESET);

  /*Configure GPIO pins : KEY_C4_Pin KEY_C3_Pin KEY_C2_Pin KEY_C1_Pin */
  GPIO_InitStruct.Pin = KEY_C4_Pin|KEY_C3_Pin|KEY_C2_Pin|KEY_C1_Pin;
  GPIO_InitStruct.Mode = GPIO_MODE_INPUT;
  GPIO_InitStruct.Pull = GPIO_PULLDOWN;
  HAL_GPIO_Init(GPIOA, &GPIO_InitStruct);

  /*Configure GPIO pins : KEY_R4_Pin KEY_R3_Pin KEY_R2_Pin KEY_R1_Pin */
  GPIO_InitStruct.Pin = KEY_R4_Pin|KEY_R3_Pin|KEY_R2_Pin|KEY_R1_Pin;
  GPIO_InitStruct.Mode = GPIO_MODE_OUTPUT_PP;
  GPIO_InitStruct.Pull = GPIO_NOPULL;
  GPIO_InitStruct.Speed = GPIO_SPEED_FREQ_LOW;
  HAL_GPIO_Init(GPIOA, &GPIO_InitStruct);

  /*Configure GPIO pins : DHT_Pin LID_TRIG_Pin LVL_TRIG_Pin */
  GPIO_InitStruct.Pin = DHT_Pin|LID_TRIG_Pin|LVL_TRIG_Pin;
  GPIO_InitStruct.Mode = GPIO_MODE_OUTPUT_PP;
  GPIO_InitStruct.Pull = GPIO_NOPULL;
  GPIO_InitStruct.Speed = GPIO_SPEED_FREQ_LOW;
  HAL_GPIO_Init(GPIOB, &GPIO_InitStruct);

  /*Configure GPIO pins : LID_ECHO_Pin LVL_ECHO_Pin */
  GPIO_InitStruct.Pin = LID_ECHO_Pin|LVL_ECHO_Pin;
  GPIO_InitStruct.Mode = GPIO_MODE_INPUT;
  GPIO_InitStruct.Pull = GPIO_NOPULL;
  HAL_GPIO_Init(GPIOB, &GPIO_InitStruct);

  /* USER CODE BEGIN MX_GPIO_Init_2 */

  /* USER CODE END MX_GPIO_Init_2 */
}

/* USER CODE BEGIN 4 */

/* USER CODE END 4 */

/**
  * @brief  This function is executed in case of error occurrence.
  * @retval None
  */
void Error_Handler(void)
{
  /* USER CODE BEGIN Error_Handler_Debug */
  /* User can add his own implementation to report the HAL error return state */
  __disable_irq();
  while (1)
  {
  }
  /* USER CODE END Error_Handler_Debug */
}
#ifdef USE_FULL_ASSERT
/**
  * @brief  Reports the name of the source file and the source line number
  *         where the assert_param error has occurred.
  * @param  file: pointer to the source file name
  * @param  line: assert_param error line source number
  * @retval None
  */
void assert_failed(uint8_t *file, uint32_t line)
{
  /* USER CODE BEGIN 6 */
  /* User can add his own implementation to report the file name and line number,
     ex: printf("Wrong parameters value: file %s on line %d\r\n", file, line) */
  /* USER CODE END 6 */
}
#endif /* USE_FULL_ASSERT */