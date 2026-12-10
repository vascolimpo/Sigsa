/* Gestão de Salas — comportamentos comuns (sem dependências) */
document.addEventListener("DOMContentLoaded", function () {

    // 1) Destaca no menu a secção onde o utilizador está.
    var caminho = window.location.pathname;
    document.querySelectorAll(".menu a").forEach(function (a) {
        var destino = a.getAttribute("href");
        if (!destino) { return; }
        var activo = destino === "/" ? caminho === "/" : (caminho === destino || caminho.indexOf(destino + "/") === 0);
        if (activo) { a.classList.add("ativo"); a.setAttribute("aria-current", "page"); }
    });

    // Migalhas: "Início › Página". As páginas que já têm migalhas ganham o "Início"; as outras recebem-nas.
    var inicio = document.querySelector(".menu a");
    var titulo = document.querySelector(".cabecalho-pagina h1");
    if (inicio && titulo && caminho !== "/") {
        var href = inicio.getAttribute("href");
        var existente = document.querySelector(".cabecalho-pagina .migalhas");
        if (existente) {
            existente.innerHTML = '<a href="' + href + '">Início</a> › ' + existente.innerHTML.replace(" / ", " › ");
        } else {
            var m = document.createElement("p");
            m.className = "migalhas";
            var a = document.createElement("a");
            a.href = href; a.textContent = "Início";
            m.appendChild(a);
            m.appendChild(document.createTextNode(" › " + titulo.textContent));
            titulo.parentNode.insertBefore(m, titulo);
        }
    }

    // 2) Pesquisa rápida + filtros nas tabelas.
    //    Pesquisa:  <input data-filtrar="#tabela" data-contagem="#contagem">
    //    Filtros:   <div class="filtros" data-tabela="#tabela" data-chips="#chips"> com controlos
    //               data-campo="estado" [data-tipo="min|desde|ate"] [data-auto] [data-rotulo="Estado"].
    //    Cada linha da tabela traz data-f-<campo>="valor" (varios valores separados por "|").
    document.querySelectorAll("input[data-filtrar]").forEach(function (campo) {
        var tabela = document.querySelector(campo.getAttribute("data-filtrar"));
        var contagem = document.querySelector(campo.getAttribute("data-contagem") || "");
        if (!tabela) { return; }
        var bloco = document.querySelector('.filtros[data-tabela="' + campo.getAttribute("data-filtrar") + '"]');
        var controlos = bloco ? Array.prototype.slice.call(bloco.querySelectorAll("[data-campo]")) : [];
        var chips = bloco ? document.querySelector(bloco.getAttribute("data-chips") || "") : null;
        var botaoFiltros = bloco ? bloco.querySelector(".btn-filtros") : null;
        var painel = bloco ? bloco.querySelector(".filtros-painel") : null;
        var linhas = Array.prototype.slice.call(tabela.querySelectorAll("tbody tr")).filter(function (l) {
            return !l.classList.contains("linha-vazia") && !l.classList.contains("linha-sem-resultados");
        });

        function valores(linha, campoNome) {
            var v = linha.getAttribute("data-f-" + campoNome);
            return v === null || v === "" ? [] : v.split("|");
        }

        // Selects com data-auto: as opções vêm dos valores que existem nas linhas.
        controlos.forEach(function (c) {
            if (!c.hasAttribute("data-auto")) { return; }
            var vistos = {};
            linhas.forEach(function (l) { valores(l, c.getAttribute("data-campo")).forEach(function (v) { vistos[v] = true; }); });
            Object.keys(vistos).sort(function (a, b) { return a.localeCompare(b, "pt", { numeric: true }); })
                .forEach(function (v) { var o = document.createElement("option"); o.value = v; o.textContent = v; c.appendChild(o); });
        });

        function passa(linha, c) {
            var v = c.value;
            if (v === "") { return true; }
            var nome = c.getAttribute("data-campo"), tipo = c.getAttribute("data-tipo") || "igual";
            var vs = valores(linha, nome);
            if (tipo === "min") { return vs.length > 0 && parseFloat(vs[0]) >= parseFloat(v); }
            if (tipo === "desde") { return vs.length > 0 && vs[0] >= v; }
            if (tipo === "ate") { return vs.length > 0 && vs[0] <= v; }
            return vs.indexOf(v) !== -1;
        }

        function texto(c) {
            var tipo = c.getAttribute("data-tipo") || "igual", rotulo = c.getAttribute("data-rotulo") || c.getAttribute("data-campo");
            var v = c.value;
            if (tipo === "min") { return rotulo + " ≥ " + v; }
            if (tipo === "desde" || tipo === "ate") {
                var p = v.split("-");
                return rotulo + " " + (tipo === "desde" ? "desde " : "até ") + (p.length === 3 ? p[2] + "/" + p[1] + "/" + p[0] : v);
            }
            return rotulo + ": " + (c.tagName === "SELECT" ? c.options[c.selectedIndex].textContent : v);
        }

        function desenharChips(activos) {
            if (botaoFiltros) {
                var n = botaoFiltros.querySelector(".filtros-n");
                if (n) { n.textContent = activos.length ? String(activos.length) : ""; n.hidden = activos.length === 0; }
            }
            if (!chips) { return; }
            chips.textContent = "";
            chips.hidden = activos.length === 0;
            activos.forEach(function (c) {
                var chip = document.createElement("span");
                chip.className = "chip-filtro";
                chip.appendChild(document.createTextNode(texto(c) + " "));
                var x = document.createElement("button");
                x.type = "button"; x.setAttribute("aria-label", "Remover filtro: " + texto(c)); x.textContent = "×";
                x.addEventListener("click", function () { c.value = ""; actualizar(); });
                chip.appendChild(x);
                chips.appendChild(chip);
            });
            if (activos.length > 1) {
                var limpar = document.createElement("button");
                limpar.type = "button"; limpar.className = "chip-limpar"; limpar.textContent = "Limpar tudo";
                limpar.addEventListener("click", function () { controlos.forEach(function (c) { c.value = ""; }); actualizar(); });
                chips.appendChild(limpar);
            }
        }

        // Paginacao opcional: <input data-filtrar=... data-paginar="15">
        var tamanhoPagina = parseInt(campo.getAttribute("data-paginar") || "0", 10);
        var paginar = tamanhoPagina > 0;
        var pagina = 1, casadasActuais = [], rodapePag = null;
        if (paginar) {
            rodapePag = document.createElement("div");
            rodapePag.className = "paginacao";
            var contentor = tabela.closest(".tabela-contentor");
            contentor.parentNode.insertBefore(rodapePag, contentor.nextSibling);
        }
        function desenharPagina() {
            var n = casadasActuais.length;
            var paginas = Math.max(1, Math.ceil(n / tamanhoPagina));
            if (pagina > paginas) { pagina = paginas; }
            var de = (pagina - 1) * tamanhoPagina;
            casadasActuais.forEach(function (linha, i) {
                linha.style.display = (i >= de && i < de + tamanhoPagina) ? "" : "none";
            });
            rodapePag.hidden = n <= tamanhoPagina;
            rodapePag.textContent = "";
            var info = document.createElement("span");
            info.textContent = (de + 1) + "–" + Math.min(n, de + tamanhoPagina) + " de " + n;
            var botoes = document.createElement("div");
            botoes.className = "paginacao-botoes";
            [["anterior", "Página anterior", -1, "i-chevron-left"], ["seguinte", "Página seguinte", 1, "i-chevron-right"]].forEach(function (d) {
                var b = document.createElement("button");
                b.type = "button"; b.className = "botao-secundario"; b.setAttribute("aria-label", d[1]);
                b.disabled = (d[2] < 0 && pagina <= 1) || (d[2] > 0 && pagina >= paginas);
                b.innerHTML = '<svg class="icone" aria-hidden="true"><use href="#' + d[3] + '"/></svg>';
                b.addEventListener("click", function () { pagina += d[2]; desenharPagina(); });
                botoes.appendChild(b);
            });
            var pg = document.createElement("span");
            pg.className = "paginacao-pag"; pg.textContent = "Página " + pagina + " de " + paginas;
            rodapePag.appendChild(info); rodapePag.appendChild(pg); rodapePag.appendChild(botoes);
        }

        function actualizar() {
            var termo = campo.value.trim().toLowerCase();
            var activos = controlos.filter(function (c) { return c.value !== ""; });
            var visiveis = 0;
            var casadas = [];
            linhas.forEach(function (linha) {
                var mostrar = (termo === "" || linha.textContent.toLowerCase().indexOf(termo) !== -1)
                              && activos.every(function (c) { return passa(linha, c); });
                linha.style.display = mostrar ? "" : "none";
                if (mostrar) { visiveis++; casadas.push(linha); }
            });
            if (paginar) { pagina = 1; casadasActuais = casadas; desenharPagina(); }
            tabela.__casadas = casadas;
            tabela.__filtro = [termo !== "" ? 'pesquisa "' + campo.value.trim() + '"' : ""]
                .concat(activos.map(texto)).filter(function (t) { return t !== ""; }).join("; ");
            var total = linhas.length;
            if (contagem) {
                contagem.textContent = (termo === "" && activos.length === 0)
                    ? total + (total === 1 ? " registo" : " registos")
                    : visiveis + " de " + total;
            }
            var vazio = tabela.querySelector(".linha-sem-resultados");
            if (vazio) { vazio.style.display = (total > 0 && visiveis === 0) ? "" : "none"; }
            desenharChips(activos);
        }

        campo.addEventListener("input", actualizar);
        controlos.forEach(function (c) { c.addEventListener("input", actualizar); c.addEventListener("change", actualizar); });

        if (botaoFiltros && painel) {
            botaoFiltros.addEventListener("click", function (e) {
                e.stopPropagation();
                painel.hidden = !painel.hidden;
                botaoFiltros.setAttribute("aria-expanded", painel.hidden ? "false" : "true");
            });
            painel.addEventListener("click", function (e) { e.stopPropagation(); });
            document.addEventListener("click", function () { painel.hidden = true; botaoFiltros.setAttribute("aria-expanded", "false"); });
            document.addEventListener("keydown", function (e) {
                if (e.key === "Escape" && !painel.hidden) { painel.hidden = true; botaoFiltros.focus(); }
            });
            var limparTudo = painel.querySelector("[data-limpar]");
            if (limparTudo) { limparTudo.addEventListener("click", function () { controlos.forEach(function (c) { c.value = ""; }); actualizar(); }); }
        }
        // Exportar: Excel e PDF/Imprimir, sempre com o que está filtrado neste momento.
        var barra = campo.closest(".barra-ferramentas");
        if (barra) {
            var menu = document.createElement("details");
            menu.className = "menu-vista menu-exportar";
            menu.innerHTML =
                '<summary class="botao-secundario" aria-label="Exportar esta tabela"><svg class="icone" aria-hidden="true"><use href="#i-baixar"/></svg><span>Exportar</span><svg class="icone seta-menu" aria-hidden="true"><use href="#i-baixo"/></svg></summary>' +
                '<div class="menu-vista-lista" role="menu">' +
                '<button type="button" role="menuitem" data-formato="excel"><svg class="icone" aria-hidden="true"><use href="#i-folha"/></svg>Excel (.xlsx)<small class="exportar-n"></small></button>' +
                '<button type="button" role="menuitem" data-formato="pdf"><svg class="icone" aria-hidden="true"><use href="#i-impressora"/></svg>PDF / Imprimir<small class="exportar-n"></small></button>' +
                '</div>';
            var anterior = barra.querySelector(".contagem");
            barra.insertBefore(menu, anterior);
            menu.addEventListener("toggle", function () {
                if (!menu.open) { return; }
                var n = (tabela.__casadas || []).length;
                var filtrado = linhas.length !== n;
                var texto = n + (n === 1 ? " linha" : " linhas") + (filtrado ? ", com o filtro atual" : ", tabela completa");
                menu.querySelectorAll(".exportar-n").forEach(function (e) { e.textContent = texto; });
            });
            menu.querySelectorAll("button[data-formato]").forEach(function (b) {
                b.addEventListener("click", function () {
                    menu.open = false;
                    if (b.getAttribute("data-formato") === "excel") { exportarExcel(tabela); } else { exportarPdf(tabela); }
                });
            });
        }
        actualizar();
    });
});

// Menus <details>: fecham ao clicar fora ou com Esc.
document.addEventListener("click", function (e) {
    document.querySelectorAll("details.menu-vista[open]").forEach(function (d) { if (!d.contains(e.target)) { d.open = false; } });
});
document.addEventListener("keydown", function (e) {
    if (e.key === "Escape") { document.querySelectorAll("details.menu-vista[open]").forEach(function (d) { d.open = false; }); }
});


// ---------- Exportação ----------
function textoLimpo(no) { return (no.textContent || "").replace(/\s+/g, " ").trim(); }

function tituloDaTabela(tabela) {
    var h1 = document.querySelector(".cabecalho-pagina h1");
    var base = h1 ? textoLimpo(h1) : document.title;
    var cartao = tabela.closest(".cartao");
    var h2 = cartao ? cartao.querySelector(".cartao-cabecalho h2") : null;
    return h2 ? base + " – " + textoLimpo(h2) : base;
}

function dadosDaTabela(tabela) {
    var cabecalhos = [], indices = [];
    tabela.querySelectorAll("thead th").forEach(function (th, i) {
        if (th.classList.contains("coluna-acoes")) { return; }
        cabecalhos.push(textoLimpo(th)); indices.push(i);
    });
    var linhas = (tabela.__casadas || []).map(function (tr) {
        var tds = tr.children;
        return indices.map(function (i) { return tds[i] ? textoLimpo(tds[i]) : ""; });
    });
    return { cabecalhos: cabecalhos, linhas: linhas };
}

function tokenCsrf() {
    var c = document.querySelector("input[name=_csrf]");
    return c ? c.value : "";
}

function aviso(mensagem, erro) {
    var a = document.querySelector(".aviso-flutuante");
    if (!a) {
        a = document.createElement("div");
        a.className = "aviso-flutuante";
        a.setAttribute("role", "status");
        document.body.appendChild(a);
    }
    a.textContent = mensagem;
    a.classList.toggle("aviso-erro", !!erro);
    a.hidden = false;
    clearTimeout(a.__t);
    a.__t = setTimeout(function () { a.hidden = true; }, 5000);
}

function exportarExcel(tabela) {
    var d = dadosDaTabela(tabela);
    if (d.linhas.length === 0) { aviso("Não há linhas para exportar com este filtro.", true); return; }
    var corpo = { titulo: tituloDaTabela(tabela), filtro: tabela.__filtro || "", cabecalhos: d.cabecalhos, linhas: d.linhas };
    fetch("/exportar/excel", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-CSRF-TOKEN": tokenCsrf() },
        body: JSON.stringify(corpo),
        credentials: "same-origin"
    }).then(function (r) {
        if (!r.ok) { throw new Error("estado " + r.status); }
        var cd = r.headers.get("Content-Disposition") || "";
        var m = /filename="?([^";]+)"?/.exec(cd);
        var nome = m ? m[1] : "exportacao.xlsx";
        return r.blob().then(function (b) { return { blob: b, nome: nome }; });
    }).then(function (res) {
        var url = URL.createObjectURL(res.blob);
        var a = document.createElement("a");
        a.href = url; a.download = res.nome;
        document.body.appendChild(a); a.click(); a.remove();
        setTimeout(function () { URL.revokeObjectURL(url); }, 2000);
        aviso("Ficheiro " + res.nome + " descarregado (" + d.linhas.length + (d.linhas.length === 1 ? " linha)." : " linhas)."));
    }).catch(function () {
        aviso("Não foi possível exportar. Tente novamente.", true);
    });
}

function exportarPdf(tabela) {
    var casadas = tabela.__casadas || [];
    if (casadas.length === 0) { aviso("Não há linhas para imprimir com este filtro.", true); return; }
    var titulo = tituloDaTabela(tabela);
    var utilizador = document.querySelector(".topo-nome strong");
    var agora = new Date();
    var dataTexto = agora.toLocaleDateString("pt-PT") + " " + agora.toLocaleTimeString("pt-PT", { hour: "2-digit", minute: "2-digit" });
    // Mostra todas as linhas filtradas (a paginação esconde as outras só no ecrã)
    var escondidas = [];
    casadas.forEach(function (tr) { if (tr.style.display === "none") { escondidas.push(tr); tr.style.display = ""; } });
    var cab = document.createElement("div");
    cab.className = "so-impressao cabecalho-impressao";
    var h = document.createElement("h1"); h.textContent = titulo;
    var p = document.createElement("p");
    p.textContent = "Gerado em " + dataTexto + (utilizador ? " por " + textoLimpo(utilizador) : "") + " · " + casadas.length +
        (casadas.length === 1 ? " registo" : " registos") + (tabela.__filtro ? " · Filtro: " + tabela.__filtro : " · Sem filtro");
    cab.appendChild(h); cab.appendChild(p);
    var cartao = tabela.closest(".cartao");
    document.body.classList.add("a-imprimir");
    if (cartao) { cartao.classList.add("imprimir-este"); }
    var main = document.querySelector("main.conteudo");
    (main || document.body).insertBefore(cab, (main || document.body).firstChild);
    function restaurar() {
        cab.remove();
        document.body.classList.remove("a-imprimir");
        if (cartao) { cartao.classList.remove("imprimir-este"); }
        escondidas.forEach(function (tr) { tr.style.display = "none"; });
        window.removeEventListener("afterprint", restaurar);
    }
    window.addEventListener("afterprint", restaurar);
    fetch("/exportar/impressao", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-CSRF-TOKEN": tokenCsrf() },
        body: JSON.stringify({ titulo: titulo, linhas: casadas.length }),
        credentials: "same-origin"
    }).catch(function () { /* o registo é secundário */ });
    window.print();
}


// ---------- Menu do utilizador, tema e sino de notificações ----------
document.addEventListener("DOMContentLoaded", function () {

    // Abre/fecha um painel ligado a um botão; fecha ao clicar fora ou com Esc.
    function painel(botao, caixa, aoAbrir) {
        function fechar() { caixa.hidden = true; botao.setAttribute("aria-expanded", "false"); }
        botao.addEventListener("click", function (e) {
            e.stopPropagation();
            var abrir = caixa.hidden;
            document.dispatchEvent(new CustomEvent("fechar-paineis"));
            if (abrir) { caixa.hidden = false; botao.setAttribute("aria-expanded", "true"); if (aoAbrir) { aoAbrir(); } }
        });
        document.addEventListener("fechar-paineis", fechar);
        document.addEventListener("click", function (e) { if (!caixa.hidden && !caixa.contains(e.target)) { fechar(); } });
        document.addEventListener("keydown", function (e) { if (e.key === "Escape" && !caixa.hidden) { fechar(); botao.focus(); } });
    }

    // Menu do utilizador + tema (guardado num cookie com o nome do utilizador)
    var menu = document.querySelector("[data-menu-utilizador]");
    if (menu) {
        painel(menu.querySelector(".topo-utilizador"), menu.querySelector(".menu-utilizador-painel"));
        var utilizador = (menu.getAttribute("data-utilizador") || "").replace(/[^A-Za-z0-9_]/g, "_");
        var escuroSistema = window.matchMedia ? window.matchMedia("(prefers-color-scheme: dark)") : null;
        var preferencia = menu.getAttribute("data-tema-pref") || "claro";
        function aplicar() {
            var tema = preferencia === "auto" ? (escuroSistema && escuroSistema.matches ? "escuro" : "claro") : preferencia;
            document.documentElement.setAttribute("data-tema", tema);
            // Lembra o resultado do "automático" para o servidor já desenhar a página com o tema certo (sem piscar)
            document.cookie = "gs_temares_" + utilizador + "=" + tema + "; path=/; max-age=31536000; SameSite=Lax";
        }
        aplicar();
        if (escuroSistema && escuroSistema.addEventListener) { escuroSistema.addEventListener("change", aplicar); }
        menu.querySelectorAll(".tema-opcoes button").forEach(function (botao) {
            botao.addEventListener("click", function () {
                preferencia = botao.getAttribute("data-tema");
                document.cookie = "gs_tema_" + utilizador + "=" + preferencia + "; path=/; max-age=31536000; SameSite=Lax";
                aplicar();
                menu.querySelectorAll(".tema-opcoes button").forEach(function (o) {
                    o.setAttribute("aria-pressed", o === botao ? "true" : "false");
                });
            });
        });
    }

    // Sino: situações que pedem atenção agora (não é um histórico)
    var sino = document.querySelector("[data-sino]");
    if (!sino) { return; }
    var botao = sino.querySelector(".sino-botao");
    var marca = sino.querySelector(".sino-marca");
    var lista = sino.querySelector(".sino-lista");
    var caixa = sino.querySelector(".sino-painel");
    var avisos = [];
    var aberto = null;

    function el(tag, classe, texto) {
        var e = document.createElement(tag);
        if (classe) { e.className = classe; }
        if (texto !== undefined) { e.textContent = texto; }
        return e;
    }

    function desenhar() {
        var acao = avisos.filter(function (a) { return a.nivel !== "info"; });
        var info = avisos.length - acao.length;
        if (acao.length > 0) {
            marca.hidden = false; marca.className = "sino-marca sino-vermelho";
            marca.textContent = acao.length > 9 ? "9+" : String(acao.length);
            botao.setAttribute("aria-label", "Notificações: " + acao.length + (acao.length === 1 ? " aviso a precisar de atenção" : " avisos a precisar de atenção"));
        } else if (info > 0) {
            marca.hidden = false; marca.className = "sino-marca sino-verde"; marca.textContent = "";
            botao.setAttribute("aria-label", "Notificações: " + info + (info === 1 ? " informação" : " informações") + ", nada urgente");
        } else {
            marca.hidden = true;
            botao.setAttribute("aria-label", "Notificações: sem avisos");
        }
        lista.textContent = "";
        if (avisos.length === 0) {
            var vazio = el("div", "sino-vazio");
            vazio.appendChild(el("strong", "", "Tudo em ordem"));
            vazio.appendChild(el("span", "", "Não há nada que precise da sua atenção neste momento."));
            lista.appendChild(vazio);
            return;
        }
        [["Precisam de atenção", acao], ["Para saber", avisos.filter(function (a) { return a.nivel === "info"; })]].forEach(function (grupo) {
            if (grupo[1].length === 0) { return; }
            lista.appendChild(el("div", "sino-grupo", grupo[0]));
            grupo[1].forEach(function (a) {
                var chave = a.titulo;
                var item = el("div", "sino-item sino-" + a.nivel);
                var cab = el("button", "sino-item-cab");
                cab.type = "button";
                var aberta = aberto === chave;
                cab.setAttribute("aria-expanded", aberta ? "true" : "false");
                cab.appendChild(el("span", "sino-pontinho"));
                var texto = el("span", "sino-item-texto");
                texto.appendChild(el("strong", "", a.titulo));
                if (!aberta) { texto.appendChild(el("span", "sino-resumo", a.texto)); }
                cab.appendChild(texto);
                item.appendChild(cab);
                if (aberta) {
                    var corpo = el("div", "sino-corpo");
                    corpo.appendChild(el("p", "", a.texto));
                    if (a.ligacao) {
                        var l = el("a", "botao-secundario", a.ligacaoTexto || "Ver");
                        l.href = a.ligacao;
                        corpo.appendChild(l);
                    }
                    item.appendChild(corpo);
                }
                cab.addEventListener("click", function (ev) { ev.stopPropagation(); aberto = aberta ? null : chave; desenhar(); });
                lista.appendChild(item);
            });
        });
    }

    function carregar() {
        fetch("/avisos", { credentials: "same-origin", headers: { "Accept": "application/json" } })
            .then(function (r) { if (!r.ok) { throw new Error(); } return r.json(); })
            .then(function (dados) { avisos = dados; desenhar(); })
            .catch(function () { /* mantém o que já está no ecrã */ });
    }

    painel(botao, caixa, carregar);
    desenhar();
    carregar();
    setInterval(carregar, 60000);
});

/* ------------------------------------------------------------------
   Confirmacao no estilo da aplicacao (em vez da caixa do navegador).
   Qualquer <form data-confirmar="texto"> pede confirmacao antes de enviar.
   Opcionais: data-confirmar-titulo, data-confirmar-botao, data-confirmar-perigo.
   ------------------------------------------------------------------ */
(function () {
    var dialogo = null;
    var formPendente = null;

    function criar() {
        dialogo = document.createElement("dialog");
        dialogo.className = "dialogo dialogo-confirmar";
        dialogo.setAttribute("aria-labelledby", "confirmar-titulo");
        dialogo.innerHTML =
            '<h2 id="confirmar-titulo"></h2>' +
            '<p class="dialogo-resumo" id="confirmar-texto"></p>' +
            '<div class="dialogo-acoes">' +
            '<button type="button" class="botao-secundario" data-cancelar>Cancelar</button>' +
            '<button type="button" class="botao" data-aceitar></button>' +
            '</div>';
        document.body.appendChild(dialogo);
        dialogo.querySelector("[data-cancelar]").addEventListener("click", function () {
            formPendente = null;
            dialogo.close();
        });
        dialogo.querySelector("[data-aceitar]").addEventListener("click", function () {
            var f = formPendente;
            formPendente = null;
            dialogo.close();
            if (f) {
                f.setAttribute("data-confirmado", "1");
                if (f.requestSubmit) { f.requestSubmit(); } else { f.submit(); }
            }
        });
        dialogo.addEventListener("click", function (e) {
            if (e.target === dialogo) { formPendente = null; dialogo.close(); }
        });
    }

    document.addEventListener("submit", function (e) {
        var f = e.target;
        if (!f || !f.matches || !f.matches("form[data-confirmar]")) { return; }
        if (f.getAttribute("data-confirmado") === "1") {
            f.removeAttribute("data-confirmado");
            return;
        }
        if (typeof HTMLDialogElement === "undefined") {
            if (!window.confirm(f.getAttribute("data-confirmar"))) { e.preventDefault(); }
            return;
        }
        e.preventDefault();
        if (!dialogo) { criar(); }
        formPendente = f;
        dialogo.querySelector("#confirmar-titulo").textContent = f.getAttribute("data-confirmar-titulo") || "Confirmar";
        dialogo.querySelector("#confirmar-texto").textContent = f.getAttribute("data-confirmar");
        var aceitar = dialogo.querySelector("[data-aceitar]");
        aceitar.textContent = f.getAttribute("data-confirmar-botao") || "Confirmar";
        aceitar.classList.toggle("botao-perigo", f.hasAttribute("data-confirmar-perigo"));
        dialogo.showModal();
        aceitar.focus();
    });
})();
