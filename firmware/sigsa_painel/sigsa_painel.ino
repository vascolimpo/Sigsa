/*
 * SIGSA - Painel de sala (ESP32-S3 + RC522 + ILI9341)
 * ---------------------------------------------------------------------
 * Faz, por esta ordem:
 *   1. liga ao Wi-Fi e obtém a hora (NTP);
 *   2. consulta o estado da sala (GET /api/esp32/{sala}/estado) e mostra-o no ecrã;
 *   3. envia o sinal de vida (POST /api/esp32/{sala}/heartbeat);
 *   4. lê cartões RFID e pede ao servidor que os valide (POST /api/esp32/{sala}/rfid);
 *   5. sem ligação, mantém a última informação e avisa no rodapé.
 *
 * Bibliotecas (Gestor de Bibliotecas do Arduino IDE):
 *   MFRC522 (Miguel Balboa) >= 1.4.11, Adafruit ILI9341, Adafruit GFX Library,
 *   ArduinoJson >= 7.
 * Placa: "ESP32S3 Dev Module" (core esp32 3.x), PSRAM "OPI PSRAM",
 *   USB CDC On Boot: "Enabled" (para ver o Monitor Série).
 */

#include <WiFi.h>
#include <HTTPClient.h>
#include <ArduinoJson.h>
#include <SPI.h>
#include <MFRC522.h>
#include <Adafruit_GFX.h>
#include <Adafruit_ILI9341.h>
#include <time.h>
#include "fontes_sigsa.h"   // fontes Liberation Sans (Arial) geradas para este ecrã

// =====================================================================
//  CONFIGURAÇÃO  (parâmetros do utilizador)
// =====================================================================
static const char* WIFI_SSID = "NOME_DA_REDE_WIFI";
static const char* WIFI_PASS = "PALAVRA_PASSE_WIFI";

// Endereço do servidor (IP do computador onde corre a aplicação, porta 8081)
static const char* SERVIDOR = "http://ENDERECO_DO_SERVIDOR:8081";
// Chave guardada em application.properties (dispositivos.chave)
static const char* CHAVE_DISPOSITIVO = "CHAVE_DO_DISPOSITIVO";

static const int   SALA_ID   = 1;            // id da sala na base de dados
static const char* NOME_SALA = "H2E2";     // texto mostrado no cabeçalho

// Fuso horário de Maputo (CAT, UTC+2, sem hora de Verão)
static const long  FUSO_SEGUNDOS = 2 * 3600;

// Tempos (milissegundos)
static const uint32_t INTERVALO_ESTADO    = 5000;   // consulta do estado
static const uint32_t INTERVALO_HEARTBEAT = 30000;  // sinal de vida (o servidor dá 90 s)
static const uint32_t TEMPO_HTTP          = 4000;   // limite de cada pedido
static const uint32_t TEMPO_AVISO         = 4000;   // quanto tempo dura o aviso do cartão
static const uint32_t REPETIR_CARTAO      = 2500;   // ignora o mesmo cartão durante este tempo
static const int      FALHAS_PARA_OFFLINE = 2;      // falhas seguidas para marcar "offline"

// =====================================================================
//  PINOS (conforme o esquema e a Tabela de atribuição de pinos)
// =====================================================================
// RC522 (barramento SPI próprio)
static const int RC_SCK = 4, RC_MOSI = 5, RC_MISO = 6, RC_SS = 7, RC_RST = 15;
// TFT ILI9341 (outro barramento SPI; sem MISO)
static const int TFT_SCK = 12, TFT_MOSI = 11, TFT_CS = 10, TFT_DC = 9, TFT_RST = 14;
// Sinalização
static const int PIN_LED_SYS = 1;   // sistema activo
static const int PIN_LED_RD  = 2;   // leitura de cartão
static const int PIN_BUZZER  = 42;  // PWM -> BC547 -> buzzer

// =====================================================================
//  OBJECTOS
// =====================================================================
SPIClass spiTFT(HSPI);                 // barramento do ecrã
MFRC522 leitor(RC_SS, RC_RST);         // usa o barramento SPI por omissão (FSPI)
Adafruit_ILI9341 tft(&spiTFT, TFT_DC, TFT_CS, TFT_RST);
// Todo o desenho é feito primeiro numa tela em memória (320x240) e enviada ao ecrã de uma só vez.
// Assim o texto não sai corrompido (o desenho pixel a pixel pelo SPI falhava) e não há cintilação.
GFXcanvas16* tela = nullptr;

void enviarTela(int yIni = 0, int yFim = 240) {
  if (!tela) return;
  tft.drawRGBBitmap(0, yIni, tela->getBuffer() + (size_t)yIni * 320, 320, yFim - yIni);
}

// =====================================================================
//  CORES (RGB565)
// =====================================================================
#define COR(r, g, b) ((uint16_t)((((r) & 0xF8) << 8) | (((g) & 0xFC) << 3) | ((b) >> 3)))
static const uint16_t C_FUNDO    = COR(250, 251, 250);
static const uint16_t C_TEXTO    = COR(22, 32, 26);
static const uint16_t C_TEXTO2   = COR(80, 96, 86);
static const uint16_t C_CINZA    = COR(140, 150, 144);
static const uint16_t C_CABEC    = COR(18, 80, 52);
static const uint16_t C_BRANCO   = COR(255, 255, 255);
static const uint16_t C_LIVRE    = COR(28, 140, 70);
static const uint16_t C_AGEND    = COR(224, 160, 20);
static const uint16_t C_CURSO    = COR(196, 40, 40);
static const uint16_t C_ONLINE   = COR(28, 140, 70);
static const uint16_t C_OFFLINE  = COR(196, 40, 40);
static const uint16_t C_LINHA    = COR(205, 214, 208);

// Regiões do ecrã (320 x 240, paisagem)
static const int W = 320, H = 240;
static const int Y_CABEC = 0,   H_CABEC = 28;
static const int Y_BANDA = 28,  H_BANDA = 34;
static const int Y_CORPO = 62,  H_CORPO = 112;   // até 174
static const int Y_PROX  = 176, H_PROX  = 32;    // até 208
static const int Y_RODAPE = 210, H_RODAPE = 30;  // até 240

// =====================================================================
//  DADOS
// =====================================================================
struct Proxima {
  bool tem = false;
  bool hoje = true;
  String dia, disciplina, docente, inicio, fim, tipo;
};

struct Estado {
  String estado = "LIVRE";   // LIVRE | AGENDADA | EM_CURSO
  String tipo, disciplina, docente, curso, inicio, fim, deslocadaDe;
  int nivel = 0;
  int minutos = -1;
  String aviso1;             // 1.º aviso de aula deslocada para outra sala
  int nAvisos = 0;
  Proxima prox;
};

Estado atual;               // última informação recebida
bool temEstado = false;     // já recebemos alguma vez?
String assinatura = "";     // para só redesenhar quando algo muda

bool online = false;        // ligação ao servidor
bool onlineDesenhado = true;
int falhasSeguidas = 0;
String ultimaActualizacao = "--:--";

bool precisaRedesenhar = true;
bool precisaRodape = true;

uint32_t tEstado = 0, tHeartbeat = 0, tWifi = 0;

// aviso sobre o corpo (resultado da leitura do cartão)
bool avisoActivo = false;
uint32_t avisoFim = 0;

// leitura de cartão
String ultimoUid = "";
uint32_t ultimoUidT = 0;
uint32_t ledRdFim = 0;

// =====================================================================
//  UTILITÁRIOS
// =====================================================================
String horaActual() {
  struct tm t;
  if (!getLocalTime(&t, 0) || t.tm_year < 120) return "--:--";
  char b[8];
  snprintf(b, sizeof b, "%02d:%02d", t.tm_hour, t.tm_min);
  return String(b);
}

// ---- Texto: fontes Liberation Sans (limpas e modernas), em Latin-1 (com todos os acentos) ----
// Dentro do programa os textos ficam em UTF-8; só na hora de desenhar se converte para Latin-1.
String latin1(const String& in) {
  String out;
  for (unsigned i = 0; i < in.length(); i++) {
    uint8_t c = in[i];
    if (c < 0x80) { out += (char)c; continue; }
    if ((c == 0xC3 || c == 0xC2) && i + 1 < in.length()) {
      uint8_t d = in[++i];
      out += (char)((c == 0xC3) ? (d + 0x40) : d);
    } else {
      out += '?';
      while (i + 1 < in.length() && (in[i + 1] & 0xC0) == 0x80) i++;
    }
  }
  return out;
}

int larg(const String& s, const GFXfont* f) {
  int16_t x1, y1; uint16_t w, h;
  tela->setFont(f);
  tela->getTextBounds(latin1(s), 0, 0, &x1, &y1, &w, &h);
  return (int)w;
}

// Corta o texto (UTF-8) para caber em 'largura' pixéis, acrescentando "..."
String ajustar(const String& s, int largura, const GFXfont* f) {
  if (larg(s, f) <= largura) return s;
  String t = s;
  while (t.length() > 1) {
    int i = t.length() - 1;
    while (i > 0 && (t[i] & 0xC0) == 0x80) i--;
    t.remove(i);
    if (larg(t + "...", f) <= largura) return t + "...";
  }
  return t;
}

// Divide em até 'maxLinhas' linhas por palavras. Devolve o número de linhas usadas.
int quebrar(const String& texto, int largura, const GFXfont* f, String* linhas, int maxLinhas) {
  int n = 0;
  String atual = "";
  int pos = 0;
  while (pos <= (int)texto.length() && n < maxLinhas) {
    int sp = texto.indexOf(' ', pos);
    String palavra = (sp < 0) ? texto.substring(pos) : texto.substring(pos, sp);
    String tentativa = atual.length() ? atual + " " + palavra : palavra;
    if (larg(tentativa, f) <= largura || atual.length() == 0) {
      atual = tentativa;
    } else {
      linhas[n++] = atual;
      atual = palavra;
    }
    if (sp < 0) break;
    pos = sp + 1;
  }
  if (n < maxLinhas && atual.length()) linhas[n++] = atual;
  if (n == maxLinhas) linhas[n - 1] = ajustar(linhas[n - 1], largura, f);
  return n;
}

// Escreve texto na tela. (x, yBase) = início da linha de base do texto.
void texto(int x, int yBase, const String& s, const GFXfont* f, uint16_t cor) {
  tela->setFont(f);
  tela->setTextColor(cor);
  tela->setTextWrap(false);
  tela->setCursor(x, yBase);
  tela->print(latin1(s));
}

void textoDireita(int xDireita, int yBase, const String& s, const GFXfont* f, uint16_t cor) {
  texto(xDireita - larg(s, f), yBase, s, f, cor);
}

void textoCentro(int yBase, const String& s, const GFXfont* f, uint16_t cor) {
  texto((W - larg(s, f)) / 2, yBase, s, f, cor);
}

// =====================================================================
//  SOM E LUZES
// =====================================================================
void somLigar(int freq) {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcWriteTone(PIN_BUZZER, freq);
#else
  ledcWriteTone(0, freq);
#endif
}

void somIniciar() {
#if ESP_ARDUINO_VERSION_MAJOR >= 3
  ledcAttach(PIN_BUZZER, 2700, 8);
#else
  ledcSetup(0, 2700, 8);
  ledcAttachPin(PIN_BUZZER, 0);
#endif
  somLigar(0);
}

void bip(int freq, int ms) {
  somLigar(freq);
  delay(ms);
  somLigar(0);
}

void somSucesso() { bip(2700, 110); delay(60); bip(3400, 160); }
void somFim()     { bip(3400, 110); delay(60); bip(2700, 160); }
void somErro()    { bip(1200, 350); delay(80); bip(1200, 350); }
void somLigacao() { bip(1800, 60); }

// =====================================================================
//  DESENHO  (tudo na tela em memória; enviarTela() mostra no ecrã)
// =====================================================================
void desenharCabecalho() {
  tela->fillRect(0, Y_CABEC, W, H_CABEC, C_CABEC);
  texto(8, 21, String(NOME_SALA), &FonteGra, C_BRANCO);
  textoDireita(W - 8, 20, "SIGSA", &FonteMedB, COR(190, 225, 205));
}

void desenharBanda(const String& rotulo, uint16_t cor, uint16_t corTexto) {
  tela->fillRect(0, Y_BANDA, W, H_BANDA, cor);
  texto(10, Y_BANDA + 26, rotulo, &FonteEno, corTexto);
}

void desenharRodape() {
  if (online) {
    tela->fillRect(0, Y_RODAPE, W, H_RODAPE, COR(228, 242, 233));
    tela->fillCircle(14, Y_RODAPE + 15, 5, C_ONLINE);
    texto(26, Y_RODAPE + 21, "Dispositivo online", &FonteMedB, C_ONLINE);
    textoDireita(W - 8, Y_RODAPE + 20, "act. " + ultimaActualizacao, &FontePeq, C_TEXTO2);
  } else {
    tela->fillRect(0, Y_RODAPE, W, H_RODAPE, C_OFFLINE);
    texto(8, Y_RODAPE + 15, "Dispositivo offline", &FonteMedB, C_BRANCO);
    String l2 = "A informação pode estar desatualizada (últ. " + ultimaActualizacao + ")";
    texto(8, Y_RODAPE + 27, ajustar(l2, W - 14, &FontePeq), &FontePeq, C_BRANCO);
  }
  enviarTela(Y_RODAPE, H);
  onlineDesenhado = online;
  precisaRodape = false;
}

String textoCurso() {
  String s;
  if (atual.curso.length()) {
    s = atual.curso;
    if (atual.nivel > 0) s += " - Nível " + String(atual.nivel);
  }
  return s;
}

void desenharProxima() {
  tela->fillRect(0, Y_PROX, W, H_PROX, C_FUNDO);
  tela->drawFastHLine(0, Y_PROX, W, C_LINHA);
  if (!atual.prox.tem) {
    texto(10, Y_PROX + 21, "Sem mais aulas previstas.", &FonteMed, C_TEXTO2);
    return;
  }
  const Proxima& p = atual.prox;
  String quando = p.hoje ? p.inicio : (p.dia + " " + p.inicio);
  texto(10, Y_PROX + 13, "Próxima: " + quando, &FontePeqB, C_TEXTO2);
  String linha = p.disciplina;
  if (p.docente.length()) linha += "  |  " + p.docente;
  texto(10, Y_PROX + 27, ajustar(linha, W - 20, &FontePeq), &FontePeq, C_TEXTO);
}

void desenharCorpo() {
  tela->fillRect(0, Y_CORPO, W, H_CORPO, C_FUNDO);
  const Estado& e = atual;

  if (e.estado == "LIVRE") {
    if (e.nAvisos > 0) {
      texto(10, Y_CORPO + 22, "Aula deslocada para outra sala", &FonteMedB, C_AGEND);
      String l[4];
      int n = quebrar(e.aviso1, W - 20, &FonteMed, l, 4);
      for (int i = 0; i < n; i++) texto(10, Y_CORPO + 46 + i * 20, l[i], &FonteMed, C_TEXTO);
      if (e.nAvisos > 1) texto(10, Y_CORPO + 46 + n * 20 + 4, "+ " + String(e.nAvisos - 1) + " aviso(s)", &FontePeq, C_TEXTO2);
    } else {
      textoCentro(Y_CORPO + 62, "Pode entrar.", &FonteEno, C_TEXTO2);
    }
    return;
  }

  // AGENDADA ou EM_CURSO
  String l[2];
  int n = quebrar(e.disciplina, W - 20, &FonteGra, l, 2);
  int y = Y_CORPO + 20;
  for (int i = 0; i < n; i++) { texto(10, y, l[i], &FonteGra, C_TEXTO); if (i < n - 1) y += 22; }
  if (e.docente.length()) { y += 21; texto(10, y, ajustar(e.docente, W - 20, &FonteMed), &FonteMed, C_TEXTO); }
  if (e.deslocadaDe.length() && y <= 126) {
    y += 19;
    texto(10, y, ajustar("Deslocada da sala " + e.deslocadaDe, W - 20, &FonteMedB), &FonteMedB, C_AGEND);
  }
  String c = textoCurso();
  if (c.length() && y <= 126) { y += 19; texto(10, y, ajustar(c, W - 20, &FonteMed), &FonteMed, C_TEXTO2); }

  // linha do horário (fixa, no fim do corpo)
  int yh = Y_CORPO + H_CORPO - 7;
  tela->drawFastHLine(10, yh - 20, W - 20, C_LINHA);
  texto(10, yh, e.inicio + " - " + e.fim, &FonteMedB, C_TEXTO);
  if (e.estado == "EM_CURSO" && e.minutos >= 0) {
    String s = String(e.minutos) + " min";
    if (!online) textoDireita(W - 10, yh, "Faltam " + s + " (?)", &FonteMed, C_CINZA);
    else textoDireita(W - 10, yh, "Faltam " + s, &FonteMedB, C_CURSO);
  } else if (e.estado == "AGENDADA") {
    textoDireita(W - 10, yh, "Aguarda o docente", &FonteMed, C_TEXTO2);
  }
}

void desenharTudo() {
  tela->fillScreen(C_FUNDO);
  desenharCabecalho();
  if (!temEstado) {
    desenharBanda("A LIGAR...", C_CINZA, C_BRANCO);
    textoCentro(Y_CORPO + 56, online ? "A obter o estado da sala" : "À espera da ligação", &FonteMed, C_TEXTO2);
  } else {
    if (atual.estado == "EM_CURSO")
      desenharBanda(atual.tipo == "RESERVA" ? "SALA RESERVADA" : "AULA EM CURSO", C_CURSO, C_BRANCO);
    else if (atual.estado == "AGENDADA")
      desenharBanda(atual.tipo == "RESERVA" ? "RESERVA PREVISTA" : "AULA AGENDADA", C_AGEND, C_TEXTO);
    else
      desenharBanda("SALA LIVRE", C_LIVRE, C_BRANCO);
    desenharCorpo();
    desenharProxima();
  }
  desenharRodape();   // envia só o rodapé...
  enviarTela();       // ...e depois a tela completa
  precisaRedesenhar = false;
}

// Aviso por cima do corpo e da banda (resultado da leitura do cartão)
void mostrarAviso(const String& titulo, const String& l1, const String& l2, bool bom) {
  uint16_t cor = bom ? C_LIVRE : C_CURSO;
  tela->fillRect(0, Y_BANDA, W, Y_PROX + H_PROX - Y_BANDA, cor);
  textoCentro(Y_BANDA + 42, ajustar(titulo, W - 16, &FonteEno), &FonteEno, C_BRANCO);
  String l[2];
  if (l1.length()) {
    int n = quebrar(l1, W - 24, &FonteGra, l, 2);
    for (int i = 0; i < n; i++) textoCentro(Y_BANDA + 86 + i * 24, l[i], &FonteGra, C_BRANCO);
  }
  if (l2.length()) textoCentro(Y_BANDA + 150, ajustar(l2, W - 16, &FonteMed), &FonteMed, C_BRANCO);
  enviarTela(Y_BANDA, Y_PROX + H_PROX);
  avisoActivo = true;
  avisoFim = millis() + TEMPO_AVISO;
}

// =====================================================================
//  REDE
// =====================================================================
bool pedido(const char* metodo, const String& caminho, const String& corpo, JsonDocument& resp, int* codigo) {
  if (WiFi.status() != WL_CONNECTED) { *codigo = -1; return false; }
  HTTPClient http;
  http.setTimeout(TEMPO_HTTP);
  http.setConnectTimeout(TEMPO_HTTP);
  String url = String(SERVIDOR) + caminho;
  if (!http.begin(url)) { *codigo = -2; return false; }
  http.addHeader("X-Chave-Dispositivo", CHAVE_DISPOSITIVO);
  http.addHeader("Accept", "application/json");
  int c;
  if (String(metodo) == "POST") {
    http.addHeader("Content-Type", "application/json");
    c = http.POST(corpo);
  } else {
    c = http.GET();
  }
  *codigo = c;
  bool ok = false;
  if (c == 200) {
    String txt = http.getString();
    DeserializationError err = deserializeJson(resp, txt);
    ok = !err;
    if (err) Serial.printf("JSON invalido: %s\n", err.c_str());
  }
  http.end();
  return ok;
}

void marcarSucesso() {
  falhasSeguidas = 0;
  if (!online) {
    online = true;
    precisaRodape = true;
    Serial.println("Servidor: ligação restabelecida");
  }
  String h = horaActual();
  if (h != ultimaActualizacao) { ultimaActualizacao = h; precisaRodape = true; }   // actualiza a hora "act."
  digitalWrite(PIN_LED_SYS, HIGH);
}

void marcarFalha(const char* quem, int codigo) {
  Serial.printf("Falha (%s): codigo %d\n", quem, codigo);
  falhasSeguidas++;
  if (falhasSeguidas >= FALHAS_PARA_OFFLINE && online) {
    online = false;
    precisaRodape = true;
    if (temEstado && atual.estado == "EM_CURSO") precisaRedesenhar = true;  // mostra "(?)"
    Serial.println("Servidor: offline (a manter a última informação)");
  }
  if (!temEstado && !online) precisaRedesenhar = true;
}

String js(JsonVariantConst v) { return v.isNull() ? String("") : String(v.as<const char*>()); }

void lerEstado(JsonDocument& d) {
  Estado e;
  e.estado = js(d["estado"]);
  if (e.estado == "") e.estado = "LIVRE";
  e.tipo = js(d["tipo"]);
  e.disciplina = js(d["disciplina"]);
  e.docente = js(d["docente"]);
  e.curso = js(d["curso"]);
  e.nivel = d["nivel"].isNull() ? 0 : d["nivel"].as<int>();
  e.inicio = js(d["horaInicio"]);
  e.fim = js(d["horaFim"]);
  e.minutos = d["minutosRestantes"].isNull() ? -1 : d["minutosRestantes"].as<int>();
  e.deslocadaDe = js(d["deslocadaDe"]);

  JsonArrayConst av = d["avisos"].as<JsonArrayConst>();
  e.nAvisos = av.isNull() ? 0 : av.size();
  if (e.nAvisos > 0) {
    JsonObjectConst a = av[0];
    e.aviso1 = js(a["disciplina"]) + " (" + js(a["horaInicio"]) + ") foi para a sala " + js(a["salaDestino"]);
  }

  JsonObjectConst p = d["proxima"].as<JsonObjectConst>();
  if (!p.isNull()) {
    e.prox.tem = true;
    e.prox.hoje = p["hoje"].isNull() ? true : p["hoje"].as<bool>();
    e.prox.dia = js(p["diaSemana"]);
    e.prox.disciplina = js(p["disciplina"]);
    e.prox.docente = js(p["docente"]);
    e.prox.inicio = js(p["horaInicio"]);
    e.prox.fim = js(p["horaFim"]);
    e.prox.tipo = js(p["tipo"]);
  }

  String sig = e.estado + "|" + e.tipo + "|" + e.disciplina + "|" + e.docente + "|" + e.curso + "|" + e.nivel +
               "|" + e.inicio + "|" + e.fim + "|" + e.minutos + "|" + e.deslocadaDe + "|" + e.nAvisos + "|" + e.aviso1 +
               "|" + e.prox.tem + e.prox.hoje + e.prox.dia + e.prox.disciplina + e.prox.docente + e.prox.inicio;
  if (!temEstado || sig != assinatura) {
    atual = e;
    assinatura = sig;
    temEstado = true;
    precisaRedesenhar = true;
  }
}

void consultarEstado() {
  JsonDocument d;
  int c;
  if (pedido("GET", "/api/esp32/" + String(SALA_ID) + "/estado", "", d, &c)) {
    marcarSucesso();
    lerEstado(d);
  } else {
    marcarFalha("estado", c);
  }
}

void enviarHeartbeat() {
  JsonDocument d;
  int c;
  if (pedido("POST", "/api/esp32/" + String(SALA_ID) + "/heartbeat", "{}", d, &c)) {
    marcarSucesso();
  } else {
    marcarFalha("heartbeat", c);
  }
}

String mensagemErro(const String& e) {
  if (e == "cartao_nao_reconhecido")      return "Cartão não reconhecido";
  if (e == "docente_inativo")             return "Docente inativo";
  if (e == "sala_ja_em_uso")              return "A sala já está em uso";
  if (e == "aula_ja_terminada")           return "Esta aula já terminou";
  if (e == "reserva_libertada")           return "A reserva já foi libertada";
  if (e == "docente_nao_pertence_a_aula") return "Sem aula sua agendada agora";
  return e.length() ? e : String("Erro desconhecido");
}

void tratarCartao(const String& uid) {
  Serial.printf("Cartao: %s\n", uid.c_str());
  digitalWrite(PIN_LED_RD, HIGH);
  ledRdFim = millis() + 400;

  JsonDocument d;
  int c;
  String corpo = "{\"uid\":\"" + uid + "\"}";
  bool ok = pedido("POST", "/api/esp32/" + String(SALA_ID) + "/rfid", corpo, d, &c);

  if (!ok) {
    marcarFalha("rfid", c);
    somErro();
    mostrarAviso("Sem ligação", "Não é possível validar o cartão", "Tente de novo daqui a pouco", false);
    return;
  }
  marcarSucesso();
  bool sucesso = d["sucesso"].as<bool>();
  String tipo = js(d["tipo"]);
  if (sucesso && tipo == "INICIO") {
    somSucesso();
    String det = js(d["horaInicio"]) + " - " + js(d["horaFim"]);
    mostrarAviso("Aula iniciada", js(d["disciplina"]), js(d["docente"]) + "  " + det, true);
  } else if (sucesso && tipo == "FIM") {
    somFim();
    mostrarAviso("Aula terminada", "Sala libertada", "", true);
  } else {
    somErro();
    mostrarAviso("Cartão recusado", mensagemErro(js(d["erro"])), "", false);
  }
  tEstado = 0;   // actualiza o estado já a seguir
}

// =====================================================================
//  WI-FI
// =====================================================================
void iniciarWifi() {
  WiFi.mode(WIFI_STA);
  WiFi.setAutoReconnect(true);
  WiFi.begin(WIFI_SSID, WIFI_PASS);
  Serial.printf("A ligar ao Wi-Fi '%s'...\n", WIFI_SSID);
}

void vigiarWifi() {
  if (WiFi.status() == WL_CONNECTED) return;
  if (millis() - tWifi < 10000) return;
  tWifi = millis();
  Serial.println("Wi-Fi perdido: a tentar de novo...");
  WiFi.disconnect();
  WiFi.begin(WIFI_SSID, WIFI_PASS);
}

// =====================================================================
//  ARRANQUE E CICLO PRINCIPAL
// =====================================================================
void setup() {
  Serial.begin(115200);
  delay(300);
  Serial.println("\nSIGSA - painel de sala");

  pinMode(PIN_LED_SYS, OUTPUT);
  pinMode(PIN_LED_RD, OUTPUT);
  digitalWrite(PIN_LED_SYS, LOW);
  digitalWrite(PIN_LED_RD, LOW);
  somIniciar();

  // Ecrã
  spiTFT.begin(TFT_SCK, -1, TFT_MOSI, -1);
  tft.begin(20000000);
  tft.setRotation(1);            // paisagem 320x240
  tela = new GFXcanvas16(320, 240);
  if (!tela || !tela->getBuffer()) {
    Serial.println("SEM MEMORIA para a tela do ecrã");
    tft.fillScreen(COR(255, 0, 0));
    while (true) delay(1000);
  }
  tela->fillScreen(C_FUNDO);
  desenharCabecalho();
  desenharBanda("A LIGAR...", C_CINZA, C_BRANCO);
  textoCentro(Y_CORPO + 56, "A ligar ao Wi-Fi", &FonteMed, C_TEXTO2);
  enviarTela();

  // Leitor RFID
  SPI.begin(RC_SCK, RC_MISO, RC_MOSI, -1);   // pinos do RC522 no barramento por omissão
  leitor.PCD_Init();
  byte v = leitor.PCD_ReadRegister(MFRC522::VersionReg);
  Serial.printf("RC522 versao: 0x%02X %s\n", v, (v == 0x00 || v == 0xFF) ? "(NAO RESPONDE: verifique as ligacoes)" : "");
  if (v == 0x00 || v == 0xFF) {
    textoCentro(Y_CORPO + 90, "Leitor RFID sem resposta", &FonteMedB, C_CURSO);
    enviarTela();
  }

  // Rede e hora
  iniciarWifi();
  uint32_t t0 = millis();
  while (WiFi.status() != WL_CONNECTED && millis() - t0 < 15000) delay(250);
  if (WiFi.status() == WL_CONNECTED) {
    Serial.printf("Wi-Fi ligado, IP %s\n", WiFi.localIP().toString().c_str());
    configTime(FUSO_SEGUNDOS, 0, "pool.ntp.org", "time.google.com");
  }
  somLigacao();
  precisaRedesenhar = true;
  tEstado = 0;
  tHeartbeat = 0;
}

void loop() {
  uint32_t agora = millis();
  vigiarWifi();

  // 1) cartão RFID (prioritário)
  if (!avisoActivo && leitor.PICC_IsNewCardPresent() && leitor.PICC_ReadCardSerial()) {
    String uid = "";
    for (byte i = 0; i < leitor.uid.size; i++) {
      char b[3];
      snprintf(b, sizeof b, "%02X", leitor.uid.uidByte[i]);
      uid += b;
    }
    leitor.PICC_HaltA();
    leitor.PCD_StopCrypto1();
    if (uid != ultimoUid || agora - ultimoUidT > REPETIR_CARTAO) {
      ultimoUid = uid;
      ultimoUidT = millis();
      tratarCartao(uid);
    }
  }

  // 2) fim do aviso do cartão
  if (avisoActivo && (int32_t)(agora - avisoFim) >= 0) {
    avisoActivo = false;
    precisaRedesenhar = true;
  }

  // 3) consulta do estado e sinal de vida
  if (!avisoActivo && (agora - tEstado >= INTERVALO_ESTADO || tEstado == 0)) {
    tEstado = agora;
    consultarEstado();
  }
  if (agora - tHeartbeat >= INTERVALO_HEARTBEAT || tHeartbeat == 0) {
    tHeartbeat = agora;
    enviarHeartbeat();
  }

  // 4) LEDs
  if (ledRdFim && (int32_t)(agora - ledRdFim) >= 0) { digitalWrite(PIN_LED_RD, LOW); ledRdFim = 0; }
  if (online) digitalWrite(PIN_LED_SYS, HIGH);
  else        digitalWrite(PIN_LED_SYS, (agora / 500) % 2 ? HIGH : LOW);   // pisca quando offline

  // 5) ecrã
  if (!avisoActivo) {
    if (precisaRedesenhar) desenharTudo();
    else if (precisaRodape || online != onlineDesenhado) desenharRodape();
  }
  delay(20);
}