/*
 * SIGSA - LEITOR DE REGISTO DE CARTÕES (gabinete do administrador)
 *
 * Como usar:
 *   1. Na aplicação web, abra o formulário do docente e clique em "Ler cartão".
 *   2. Aproxime o cartão deste leitor (tem 60 s).
 *   3. O UID aparece sozinho no formulário; grave o docente.
 *   Repita para cada cartão/docente.
 *
 * Este programa só lê o UID e envia-o ao servidor (POST /api/esp32/registo).
 * Não mexe no estado das salas. Usa a mesma placa e o mesmo hardware do painel.
 *
 * Bibliotecas: MFRC522 (Miguel Balboa), Adafruit ILI9341, Adafruit GFX Library, ArduinoJson não é preciso.
 * Placa: "ESP32S3 Dev Module" (core esp32 3.x), USB CDC On Boot: Enabled.
 */
#include <SPI.h>
#include <WiFi.h>
#include <HTTPClient.h>
#include <MFRC522.h>
#include <Adafruit_GFX.h>
#include <Adafruit_ILI9341.h>

// ---- Configuração (igual à do painel) ----
static const char* WIFI_SSID = "NOME_DA_REDE_WIFI";
static const char* WIFI_PASS = "PALAVRA_PASSE_WIFI";
static const char* SERVIDOR  = "http://ENDERECO_DO_SERVIDOR:8081";   // IP do PC onde corre o SIGSA
static const char* CHAVE_DISPOSITIVO = "CHAVE_DO_DISPOSITIVO";

// ---- Pinos (conforme o esquema) ----
static const int RC_SCK = 4, RC_MOSI = 5, RC_MISO = 6, RC_SS = 7, RC_RST = 15;
static const int TFT_SCK = 12, TFT_MOSI = 11, TFT_CS = 10, TFT_DC = 9, TFT_RST = 14;
static const int PIN_LED_SYS = 1, PIN_LED_RD = 2, PIN_BUZZER = 42;

SPIClass spiTFT(HSPI);
MFRC522 leitor(RC_SS, RC_RST);
Adafruit_ILI9341 tft(&spiTFT, TFT_DC, TFT_CS, TFT_RST);

#define COR(r, g, b) ((uint16_t)((((r) & 0xF8) << 8) | (((g) & 0xFC) << 3) | ((b) >> 3)))
static const uint16_t C_FUNDO = COR(10, 20, 15), C_TEXTO = COR(235, 245, 238),
                      C_VERDE = COR(40, 200, 100), C_AMAR = COR(240, 190, 40),
                      C_VERM = COR(220, 60, 60), C_CINZA = COR(150, 165, 155);

int enviados = 0;
uint32_t ledFim = 0, ultimoWifi = 0;

void somTom(int freq) {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcWriteTone(PIN_BUZZER, freq);
#else
  ledcWriteTone(0, freq);
#endif
}
void bip(int freq, int ms) { somTom(freq); delay(ms); somTom(0); }

void ecra(const char* titulo, uint16_t cor, const String& l1 = "", const String& l2 = "", const String& l3 = "") {
  tft.fillScreen(C_FUNDO);
  tft.setTextSize(3); tft.setTextColor(cor);     tft.setCursor(15, 15);  tft.print(titulo);
  tft.setTextSize(2); tft.setTextColor(C_TEXTO); tft.setCursor(15, 80);  tft.print(l1);
  tft.setTextColor(C_CINZA);                     tft.setCursor(15, 115); tft.print(l2);
                                                 tft.setCursor(15, 150); tft.print(l3);
  tft.setTextSize(1); tft.setTextColor(C_CINZA); tft.setCursor(15, 222);
  tft.print(WiFi.status() == WL_CONNECTED ? "Wi-Fi ligado" : "Wi-Fi desligado");
  tft.print("   Cartoes enviados: "); tft.print(enviados);
}
void ecraEspera() {
  ecra("Registar cartao", C_VERDE, "Aproxime o cartao", "Antes, clique em", "\"Ler cartao\" no site");
}

void ligarWifi() {
  WiFi.mode(WIFI_STA);
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  ecra("A ligar ao Wi-Fi", C_AMAR, WIFI_SSID);
  uint32_t t0 = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - t0 < 15000) { delay(250); }
  if (WiFi.status() == WL_CONNECTED) Serial.printf("Wi-Fi ligado: %s\n", WiFi.localIP().toString().c_str()); else Serial.println("Wi-Fi: falhou (vou tentar de novo)");
}

// Envia o UID. Devolve 1 = aceite (LIDO), 0 = sem pedido aberto (IGNORADO), -1 = erro de rede/servidor/chave.
int enviarUid(const String& uid, int* codigoHttp) {
  HTTPClient http;
  http.setTimeout(4000);
  if (!http.begin(String(SERVIDOR) + "/api/esp32/registo")) { *codigoHttp = -1; return -1; }
  http.addHeader("Content-Type", "application/json");
  http.addHeader("X-Chave-Dispositivo", CHAVE_DISPOSITIVO);
  int c = http.POST("{\"uid\":\"" + uid + "\"}");
  String resp = (c > 0) ? http.getString() : "";
  http.end();
  *codigoHttp = c;
  if (c != 200) return -1;
  return resp.indexOf("LIDO") >= 0 ? 1 : 0;
}

void setup() {
  Serial.begin(115200);
  delay(300);
  Serial.println("\nSIGSA - leitor de registo de cartoes");

  pinMode(PIN_LED_SYS, OUTPUT); digitalWrite(PIN_LED_SYS, HIGH);
  pinMode(PIN_LED_RD, OUTPUT);  digitalWrite(PIN_LED_RD, LOW);
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcAttach(PIN_BUZZER, 2700, 8);
#else
  ledcSetup(0, 2700, 8); ledcAttachPin(PIN_BUZZER, 0);
#endif
  somTom(0);

  spiTFT.begin(TFT_SCK, -1, TFT_MOSI, -1);
  tft.begin(20000000);
  tft.setRotation(1);

  SPI.begin(RC_SCK, RC_MISO, RC_MOSI, -1);
  leitor.PCD_Init();
  byte v = leitor.PCD_ReadRegister(MFRC522::VersionReg);
  if (v == 0x00 || v == 0xFF) {
    ecra("RC522 sem resposta", C_VERM, "Verifique as ligacoes");
    for (int i = 0; i < 3; i++) { bip(1200, 250); delay(150); }
    while (true) delay(1000);
  }

  ligarWifi();
  ecraEspera();
}

void loop() {
  uint32_t agora = millis();
  if (ledFim && (int32_t)(agora - ledFim) >= 0) { digitalWrite(PIN_LED_RD, LOW); ledFim = 0; }

  if (WiFi.status() != WL_CONNECTED && agora - ultimoWifi > 10000) {   // religa sozinho
    ultimoWifi = agora;
    WiFi.disconnect(); WiFi.begin(WIFI_SSID, WIFI_PASS);
  }

  if (!leitor.PICC_IsNewCardPresent() || !leitor.PICC_ReadCardSerial()) { delay(30); return; }

  String uid = "";
  for (byte i = 0; i < leitor.uid.size; i++) {
    char b[3];
    snprintf(b, sizeof b, "%02X", leitor.uid.uidByte[i]);
    uid += b;
  }
  leitor.PICC_HaltA();
  leitor.PCD_StopCrypto1();

  digitalWrite(PIN_LED_RD, HIGH); ledFim = millis() + 300;
  Serial.printf("Cartao lido: %s\n", uid.c_str());
  ecra("Cartao lido", C_AMAR, "UID: " + uid, "A enviar ao servidor...");

  int http = 0;
  int r = enviarUid(uid, &http);
  Serial.printf("Resposta: %d (HTTP %d)\n", r, http);

  if (r == 1) {
    enviados++;
    ecra("Enviado!", C_VERDE, "UID: " + uid, "Ja aparece no formulario", "Grave o docente no site");
    bip(2700, 100); delay(50); bip(3400, 140);
  } else if (r == 0) {
    ecra("Nao aceite", C_AMAR, "UID: " + uid, "Sem pedido aberto:", "clique em \"Ler cartao\"");
    bip(1800, 200);
  } else {
    String causa = http == 401 || http == 403 ? "Chave do dispositivo errada"
                 : http <= 0                  ? "Sem ligacao ao servidor"
                                              : "Erro HTTP " + String(http);
    ecra("Falhou", C_VERM, "UID: " + uid, causa, "Tente de novo");
    bip(1200, 250); delay(100); bip(1200, 250);
  }
  delay(2500);
  ecraEspera();
}
