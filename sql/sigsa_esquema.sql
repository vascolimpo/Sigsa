-- =====================================================================
-- SIGSA - Sistema Inteligente de Gestao de Salas de Aula
-- Esquema da base de dados "gestao_salas" (MySQL 8.0, InnoDB, utf8mb4)
-- Apenas a estrutura: este ficheiro nao contem dados.
-- Esquema obtido com mysqldump --no-data.
-- Uso:  mysql -u root -p < sigsa_esquema.sql
-- =====================================================================

CREATE DATABASE IF NOT EXISTS gestao_salas
  DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE gestao_salas;
SET NAMES utf8mb4;

-- Utilizadores da aplicacao (perfis ADMIN e MASTER)
CREATE TABLE IF NOT EXISTS `administradores` (
  `id` int NOT NULL AUTO_INCREMENT,
  `username` varchar(50) NOT NULL,
  `nome_completo` varchar(150) NOT NULL DEFAULT '',
  `email` varchar(150) DEFAULT NULL,
  `password_hash` varchar(100) NOT NULL,
  `ativo` tinyint(1) NOT NULL DEFAULT '1',
  `papel` varchar(10) NOT NULL DEFAULT 'ADMIN',
  `deve_mudar_senha` tinyint(1) NOT NULL DEFAULT '0',
  PRIMARY KEY (`id`),
  UNIQUE KEY `username` (`username`),
  UNIQUE KEY `uk_administradores_email` (`email`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Registo de accoes e de acessos
CREATE TABLE IF NOT EXISTS `auditoria` (
  `id` int NOT NULL AUTO_INCREMENT,
  `data_hora` datetime NOT NULL,
  `utilizador` varchar(60) DEFAULT NULL,
  `ip` varchar(45) DEFAULT NULL,
  `accao` varchar(20) NOT NULL,
  `detalhe` varchar(255) DEFAULT NULL,
  `resultado` varchar(10) NOT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_auditoria_data` (`data_hora`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Cursos
CREATE TABLE IF NOT EXISTS `cursos` (
  `id` int NOT NULL AUTO_INCREMENT,
  `nome` varchar(150) NOT NULL,
  `sigla` varchar(20) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `sigla` (`sigla`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Departamentos a que pertencem as salas
CREATE TABLE IF NOT EXISTS `departamentos` (
  `id` int NOT NULL AUTO_INCREMENT,
  `sigla` varchar(20) NOT NULL,
  `nome` varchar(150) NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_departamentos_sigla` (`sigla`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Docentes e o UID do cartao RFID de cada um
CREATE TABLE IF NOT EXISTS `docentes` (
  `id` int NOT NULL AUTO_INCREMENT,
  `nome` varchar(150) NOT NULL,
  `email` varchar(150) NOT NULL,
  `uid_rfid` varchar(50) DEFAULT NULL,
  `ativo` tinyint(1) NOT NULL DEFAULT '1',
  `criado_em` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `email` (`email`),
  UNIQUE KEY `uid_rfid` (`uid_rfid`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Disciplinas e o respectivo regente
CREATE TABLE IF NOT EXISTS `disciplinas` (
  `id` int NOT NULL AUTO_INCREMENT,
  `nome` varchar(150) NOT NULL,
  `codigo` varchar(20) NOT NULL,
  `regente_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `codigo` (`codigo`),
  KEY `fk_disciplina_regente` (`regente_id`),
  CONSTRAINT `fk_disciplina_regente` FOREIGN KEY (`regente_id`) REFERENCES `docentes` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Docentes assistentes de cada disciplina (N:M)
CREATE TABLE IF NOT EXISTS `disciplina_assistentes` (
  `disciplina_id` int NOT NULL,
  `docente_id` int NOT NULL,
  PRIMARY KEY (`disciplina_id`,`docente_id`),
  KEY `fk_da_docente` (`docente_id`),
  CONSTRAINT `fk_da_disciplina` FOREIGN KEY (`disciplina_id`) REFERENCES `disciplinas` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_da_docente` FOREIGN KEY (`docente_id`) REFERENCES `docentes` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Salas de aula
CREATE TABLE IF NOT EXISTS `salas` (
  `id` int NOT NULL AUTO_INCREMENT,
  `identificador` varchar(20) NOT NULL,
  `capacidade` int DEFAULT NULL,
  `departamento_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `identificador` (`identificador`),
  KEY `idx_salas_departamento` (`departamento_id`),
  CONSTRAINT `fk_salas_departamento` FOREIGN KEY (`departamento_id`) REFERENCES `departamentos` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Horario semanal: o que decorre, onde, quando e com quem
CREATE TABLE IF NOT EXISTS `horarios` (
  `id` int NOT NULL AUTO_INCREMENT,
  `sala_id` int NOT NULL,
  `disciplina_id` int NOT NULL,
  `docente_id` int NOT NULL,
  `curso_id` int NOT NULL,
  `nivel` tinyint NOT NULL,
  `turno` enum('LABORAL','POS_LABORAL') NOT NULL,
  `dia_semana` enum('SEGUNDA','TERCA','QUARTA','QUINTA','SEXTA','SABADO') NOT NULL,
  `hora_inicio` time NOT NULL,
  `hora_fim` time NOT NULL,
  PRIMARY KEY (`id`),
  KEY `fk_horarios_disciplina` (`disciplina_id`),
  KEY `fk_horarios_docente` (`docente_id`),
  KEY `fk_horarios_curso` (`curso_id`),
  KEY `idx_horarios_sala_dia` (`sala_id`,`dia_semana`),
  CONSTRAINT `fk_horarios_curso` FOREIGN KEY (`curso_id`) REFERENCES `cursos` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_horarios_disciplina` FOREIGN KEY (`disciplina_id`) REFERENCES `disciplinas` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_horarios_docente` FOREIGN KEY (`docente_id`) REFERENCES `docentes` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_horarios_sala` FOREIGN KEY (`sala_id`) REFERENCES `salas` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `chk_horario_valido` CHECK ((`hora_fim` > `hora_inicio`)),
  CONSTRAINT `chk_nivel_valido` CHECK ((`nivel` between 1 and 6))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Cursos adicionais de uma aula partilhada (N:M)
CREATE TABLE IF NOT EXISTS `horario_cursos_extra` (
  `horario_id` int NOT NULL,
  `curso_id` int NOT NULL,
  PRIMARY KEY (`horario_id`,`curso_id`),
  KEY `fk_hce_curso` (`curso_id`),
  CONSTRAINT `fk_hce_curso` FOREIGN KEY (`curso_id`) REFERENCES `cursos` (`id`) ON DELETE RESTRICT,
  CONSTRAINT `fk_hce_horario` FOREIGN KEY (`horario_id`) REFERENCES `horarios` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Aulas terminadas com o cartao, por data
CREATE TABLE IF NOT EXISTS `aulas_terminadas` (
  `id` int NOT NULL AUTO_INCREMENT,
  `horario_id` int NOT NULL,
  `data` date NOT NULL,
  `terminada_em` datetime NOT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_aula_terminada` (`horario_id`,`data`),
  CONSTRAINT `fk_terminada_horario` FOREIGN KEY (`horario_id`) REFERENCES `horarios` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Reservas pontuais de uma sala
CREATE TABLE IF NOT EXISTS `reservas` (
  `id` int NOT NULL AUTO_INCREMENT,
  `sala_id` int NOT NULL,
  `data` date NOT NULL,
  `hora_inicio` time NOT NULL,
  `hora_fim` time NOT NULL,
  `titulo` varchar(150) NOT NULL,
  `disciplina_id` int DEFAULT NULL,
  `estado` enum('ATIVA','CANCELADA','NAO_USADA') NOT NULL DEFAULT 'ATIVA',
  `iniciada_em` datetime DEFAULT NULL,
  `criada_em` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `criada_por` varchar(50) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_reservas_sala_data` (`sala_id`,`data`),
  KEY `idx_reservas_data` (`data`),
  KEY `fk_reservas_disciplina` (`disciplina_id`),
  CONSTRAINT `fk_reservas_disciplina` FOREIGN KEY (`disciplina_id`) REFERENCES `disciplinas` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_reservas_sala` FOREIGN KEY (`sala_id`) REFERENCES `salas` (`id`) ON DELETE CASCADE,
  CONSTRAINT `chk_reserva_valida` CHECK ((`hora_fim` > `hora_inicio`))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Mudanca de uma aula para outra sala, numa data
CREATE TABLE IF NOT EXISTS `deslocamentos` (
  `id` int NOT NULL AUTO_INCREMENT,
  `horario_id` int NOT NULL,
  `data` date NOT NULL,
  `sala_destino_id` int NOT NULL,
  `motivo` varchar(200) DEFAULT NULL,
  `estado` enum('ATIVO','CANCELADO') NOT NULL DEFAULT 'ATIVO',
  `criado_em` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `criado_por` varchar(50) DEFAULT NULL,
  `reserva_origem_id` int DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_deslocamentos_data` (`data`),
  KEY `idx_deslocamentos_horario_data` (`horario_id`,`data`),
  KEY `fk_deslocamentos_destino` (`sala_destino_id`),
  KEY `fk_deslocamentos_reserva` (`reserva_origem_id`),
  CONSTRAINT `fk_deslocamentos_destino` FOREIGN KEY (`sala_destino_id`) REFERENCES `salas` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_deslocamentos_horario` FOREIGN KEY (`horario_id`) REFERENCES `horarios` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_deslocamentos_reserva` FOREIGN KEY (`reserva_origem_id`) REFERENCES `reservas` (`id`) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Estado actual de cada sala e do painel
CREATE TABLE IF NOT EXISTS `estado_salas` (
  `sala_id` int NOT NULL,
  `estado` enum('LIVRE','AGENDADA','EM_CURSO') NOT NULL DEFAULT 'LIVRE',
  `horario_atual_id` int DEFAULT NULL,
  `dispositivo_online` tinyint(1) NOT NULL DEFAULT '0',
  `ultimo_heartbeat` timestamp NULL DEFAULT NULL,
  `atualizado_em` timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `docente_atual_id` int DEFAULT NULL,
  `reserva_atual_id` int DEFAULT NULL,
  PRIMARY KEY (`sala_id`),
  KEY `fk_estado_horario` (`horario_atual_id`),
  KEY `fk_estado_docente_atual` (`docente_atual_id`),
  KEY `fk_estado_reserva` (`reserva_atual_id`),
  CONSTRAINT `fk_estado_docente_atual` FOREIGN KEY (`docente_atual_id`) REFERENCES `docentes` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_estado_horario` FOREIGN KEY (`horario_atual_id`) REFERENCES `horarios` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_estado_reserva` FOREIGN KEY (`reserva_atual_id`) REFERENCES `reservas` (`id`) ON DELETE SET NULL,
  CONSTRAINT `fk_estado_sala` FOREIGN KEY (`sala_id`) REFERENCES `salas` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Codigos de uso unico para recuperar a palavra-passe
CREATE TABLE IF NOT EXISTS `codigos_recuperacao` (
  `id` int NOT NULL AUTO_INCREMENT,
  `administrador_id` int NOT NULL,
  `codigo_hash` varchar(100) NOT NULL,
  `criado_em` datetime NOT NULL,
  `expira_em` datetime NOT NULL,
  `tentativas` int NOT NULL DEFAULT '0',
  `usado_em` datetime DEFAULT NULL,
  `ip_pedido` varchar(45) DEFAULT NULL,
  PRIMARY KEY (`id`),
  KEY `idx_codigo_admin` (`administrador_id`,`criado_em`),
  KEY `idx_codigo_ip` (`ip_pedido`,`criado_em`),
  KEY `idx_codigo_expira` (`expira_em`),
  CONSTRAINT `fk_codigo_admin` FOREIGN KEY (`administrador_id`) REFERENCES `administradores` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
