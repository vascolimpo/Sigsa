# SIGSA - Sistema Inteligente de Gestão de Salas de Aula

Projecto de Curso - Engenharia Electrotécnica, Faculdade de Engenharia da UEM.
Autor: Fernando Vasco Limpo. Supervisora: Eng.ª Ivone Cipriano.

Painel de ocupação de salas (ESP32-S3, leitor RFID RC522 e ecrã TFT ILI9341) e aplicação web de gestão (Spring Boot, MySQL).

## Estrutura

| Pasta | Conteúdo |
|---|---|
| `web/` | Aplicação web (Java 17, Spring Boot 3.3.4, Thymeleaf, Hibernate) |
| `sql/sigsa_esquema.sql` | Script de criação da base de dados `gestao_salas` (sem dados) |
| `firmware/sigsa_painel/` | Programa do painel de sala (Arduino IDE) |
| `firmware/sigsa_registo/` | Programa do leitor de registo de cartões (Arduino IDE) |

## Execução da aplicação web

1. Criar a base de dados: `mysql -u root -p < sql/sigsa_esquema.sql`
2. Editar `web/src/main/resources/application.properties` e substituir os valores de exemplo (palavra-passe da base de dados, conta de correio e chave do dispositivo).
3. Na pasta `web/`: `mvn spring-boot:run`. A aplicação fica em `http://localhost:8081`.

## Firmware

Abrir cada pasta em `firmware/` na Arduino IDE (placa ESP32-S3) e substituir as constantes de exemplo (rede Wi-Fi, endereço do servidor e chave do dispositivo, a mesma de `application.properties`).
