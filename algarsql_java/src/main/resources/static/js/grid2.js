
/*
    ==========================================================================================
    comment: Componente de grade de dados com virtualizacao de linhas
    ==========================================================================================
*/

class TGrid {
    constructor(idTable, options = { fetch: false, edit: false, export: false, sorter: false }) {
        this.idTable = idTable;
        this.options = options || {};
        this.order_type = 1;
        this.tabela = document.getElementById(this.idTable);
        this.pager = document.getElementById(this.idTable + "_pager");

        this.scrollContainer = document.createElement("div");
        this.scrollContainer.className = "tgrid-virtual-container";
        this.scrollContainer.style.overflow = "auto";
        this.scrollContainer.style.position = "relative";
        this.scrollContainer.style.width = "100%";
        this.scrollContainer.style.height = "100%";
        this.scrollContainer.style.minHeight = "0";
        this.scrollContainer.style.overflowY = "auto";
        this.scrollContainer.style.overflowX = "auto";

        this.resizeObserver = new ResizeObserver(() => {
            this.renderizarJanela();
        });

        this.resizeObserver.observe(this.scrollContainer);
        this.tabela.parentNode.insertBefore(this.scrollContainer, this.tabela);
        this.scrollContainer.appendChild(this.tabela);

        this.rowHeight = Number(this.options.rowHeight) || 26;
        this.buffer = Number(this.options.buffer) || 15;
        this.indices = [];
        this.selectedCells = new Set();
        this.selectedColumns = new Set();
        this.allColumnsSelected = false;
        this.filtroAtual = "";
        this.filtroToken = 0;
        this.renderPendente = false;
        this.colunaOrdenada = -1;
        this.report = null;
        this.tabela.style.tableLayout = "fixed";
        this.tabela.style.display = "";

        this.scrollContainer.addEventListener("scroll", () => {
            if (this.renderPendente) return;
            this.renderPendente = true;
            requestAnimationFrame(() => {
                this.renderPendente = false;
                this.renderizarJanela();
            });
        });

        this.prepareControl();
    }

    addRows(novosDados) {
        if (!Array.isArray(novosDados) || novosDados.length === 0) {
            return;
        }
        const inicio = this.dados.length;
        this.dados.push(...novosDados);
        for (let i = 0; i < novosDados.length; i++) {
            this.indices.push(inicio + i);
        }
    }

    update() {
        this.renderizarJanela();
        this.atualizarStatus();
    }

    setContent(dados, columns, columns_types, limit_per_page = 5, actions = [], sql = "") {
        this.columns = ["#"].concat(columns);
        this.columns_types = columns_types || [];
        this.colunasSemRownum = columns;
        this.dados = Array.isArray(dados) ? dados : [];
        this.actions = actions || [];
        this.sql = sql;
        this.limit_per_page = limit_per_page;
        this.order_type = 1;
        this.colunaOrdenada = -1;
        this.filtroAtual = "";
        this.filtroToken++;
        this.indices = Array.from({ length: this.dados.length }, (_, i) => i);
        this.selectedCells.clear();
        this.selectedColumns.clear();
        this.allColumnsSelected = false;

        this.scrollContainer.scrollTop = 0;
        this.desenharTabela();
        this.desenharControles();
        this.atualizarStatus();
    }

    copiarSelecionados() {
        let texto = "";
        let temSelecao = false;

        for (const indiceDado of this.indices) {
            const valores = [];

            for (let coluna = 1; coluna <= this.colunasSemRownum.length; coluna++) {
                if (
                    this.allColumnsSelected ||
                    this.selectedColumns.has(coluna) ||
                    this.selectedCells.has(`${indiceDado}:${coluna}`)
                ) {
                    const nomeColuna = this.colunasSemRownum[coluna - 1];
                    valores.push(this.dados[indiceDado]?.[nomeColuna] ?? "");
                }
            }

            if (valores.length) {
                temSelecao = true;
                texto += valores.join("\t") + "\n";
            }
        }

        if (!temSelecao) {
            if (this.report) this.report.textContent = "No data Selected!";
            return;
        }

        try {
            copyToClip(texto);
            if (this.report) this.report.textContent = "Copied to Clipboard!";
        } catch (err) {
            alert(err);
        }
    }

    selectColumn(colIndex, th) {
        if (colIndex === -1) {
            this.selectedCells.clear();
            this.selectedColumns.clear();
            this.allColumnsSelected = false;
            this.tabela.querySelectorAll("td.th_selected")
                .forEach(td => td.classList.remove("th_selected"));
            return;
        }

        if (colIndex === 0) {
            this.allColumnsSelected = true;
        } else {
            this.selectedColumns.add(colIndex);
        }

        this.tabela.querySelectorAll("tbody tr.dados").forEach(tr => {
            if (colIndex === 0) {
                Array.from(tr.cells).forEach((td, idx) => {
                    if (idx > 0) td.classList.add("th_selected");
                });
            } else {
                tr.cells[colIndex]?.classList.add("th_selected");
            }
        });

        this.generateStats();
    }

    selectRow(coluna) {
        const tr = coluna.parentElement;
        const indiceDado = Number(tr.dataset.dataIndex);

        Array.from(tr.cells).forEach((td, idx) => {
            if (idx > 0) {
                this.selectedCells.add(`${indiceDado}:${idx}`);
                td.classList.add("th_selected");
            }
        });
    }

    configuraResize(th, resizer) {
        let startX;
        let startWidth;
        let startTableWidth;

        const table = th.closest("table");

        resizer.addEventListener("mousedown", (e) => {
            e.preventDefault();
            e.stopPropagation();

            startX = e.pageX;
            startWidth = th.offsetWidth;
            startTableWidth = table.offsetWidth;

            document.body.style.cursor = "col-resize";
            document.body.style.userSelect = "none";

            document.addEventListener("mousemove", mouseMove);
            document.addEventListener("mouseup", mouseUp);
        });

        function mouseMove(e) {
            const diff = e.pageX - startX;
            const newWidth = startWidth + diff;

            if (newWidth > 50) {
                th.style.width = newWidth + "px";
                table.style.width = (startTableWidth + diff) + "px";
            }
        }

        function mouseUp() {
            document.body.style.cursor = "";
            document.body.style.userSelect = "";

            document.removeEventListener("mousemove", mouseMove);
            document.removeEventListener("mouseup", mouseUp);
        }
    }

    toTimestamp(valor) {
        if (valor == null) return 0;

        const partes = String(valor).split(" ");
        const [dia, mes, ano] = (partes[0] || "").split("/");
        const [h = 0, m = 0, s = 0] = (partes[1] || "00:00:00").split(":");

        return new Date(
            Number(ano),
            Number(mes) - 1,
            Number(dia),
            Number(h),
            Number(m),
            Number(s)
        ).getTime();
    }

    ordenarMatriz(coluna_idx) {
        this.colunaOrdenada = coluna_idx;

        const tipo = String(this.columns_types[coluna_idx - 1] || "string").toLowerCase();
        const name = this.columns[coluna_idx];
        const direcao = this.order_type;

        this.indices.sort((ia, ib) => {
            let v1 = this.dados[ia]?.[name];
            let v2 = this.dados[ib]?.[name];

            if (v1 == null && v2 == null) return 0;
            if (v1 == null) return 1;
            if (v2 == null) return -1;

            if (tipo === "number") {
                v1 = Number(v1);
                v2 = Number(v2);
                return direcao === 1 ? v1 - v2 : v2 - v1;
            }

            if (tipo === "date") {
                v1 = this.toTimestamp(v1);
                v2 = this.toTimestamp(v2);
                return direcao === 1 ? v1 - v2 : v2 - v1;
            }

            return direcao === 1
                ? String(v1).localeCompare(String(v2), "pt-BR", {
                    sensitivity: "base",
                    numeric: true
                })
                : String(v2).localeCompare(String(v1), "pt-BR", {
                    sensitivity: "base",
                    numeric: true
                });
        });

        this.order_type = 1 - this.order_type;
        this.scrollContainer.scrollTop = 0;

        this.atualizarIndicadorOrdenacao();
        this.renderizarJanela();
    }

    selectCell(td, ctrlKey) {
        const indiceDado = Number(td.parentElement.dataset.dataIndex);
        const coluna = td.cellIndex;
        const chave = `${indiceDado}:${coluna}`;

        if (!ctrlKey) {
            this.selectedCells.clear();
            this.selectedColumns.clear();
            this.allColumnsSelected = false;

            this.tabela.querySelectorAll(".th_selected")
                .forEach(c => c.classList.remove("th_selected"));
        }

        if (this.selectedCells.has(chave)) {
            this.selectedCells.delete(chave);
            td.classList.remove("th_selected");
        } else {
            this.selectedCells.add(chave);
            td.classList.add("th_selected");
        }

        if (this.report) this.report.textContent = "";
    }

    desenharTabela() {
        this.tabela.innerHTML = "";
        this.tabela.style.tableLayout = "fixed";
        this.tabela.style.display = "";
        this.tabela.style.borderCollapse = "collapse";
        this.tabela.style.width = (this.columns.length * 150 + (this.actions.length ? 150 : 0)) + "px";

        const thead = this.tabela.createTHead();
        const headerRow = thead.insertRow();

        this.columns.forEach((c, colIndex) => {
            const th = document.createElement("th");

            th.textContent = c;
            th.selected = false;
            th.onclick = () => this.selectColumn(colIndex, th);
            th.style.cursor = "pointer";
            th.style.position = "sticky";
            th.style.top = "0";
            th.style.zIndex = "2";

            if (colIndex > 0 && this.options.sorter) {
                th.style.paddingLeft = "25px";
                const button_order = document.createElement("input");
                button_order.type = "button";
                button_order.value = "⇅";
                button_order.style.position = "absolute";
                button_order.style.left = "5px";
                button_order.style.top = "50%";
                button_order.style.transform = "translateY(-50%)";
                button_order.style.margin = "0px";

                button_order.onclick = (e) => {
                    e.stopPropagation();
                    this.ordenarMatriz(colIndex);
                };

                th.appendChild(button_order);
            }

            headerRow.appendChild(th);

            if (colIndex > 0) {
                const rs = document.createElement("div");
                rs.className = "resizer";
                th.appendChild(rs);
                this.configuraResize(th, rs);
            } else {
                th.style.width = "50px";
            }
        });

        this.headerRow = headerRow;

        if (this.actions.length > 0) {
            const th = document.createElement("th");
            th.textContent = "#";
            th.style.position = "sticky";
            th.style.top = "0";
            th.style.zIndex = "2";
            th.style.background = "var(--tgrid-header-bg, #e9edf2)";
            headerRow.appendChild(th);
        }

        this.tbody = this.tabela.createTBody();

        this.renderizarJanela();
        this.atualizarIndicadorOrdenacao();
    }

    criarEspacador(altura) {
        const tr = document.createElement("tr");
        tr.className = "tgrid-spacer";
        tr.setAttribute("aria-hidden", "true");

        const td = document.createElement("td");
        td.colSpan = this.columns.length + (this.actions.length > 0 ? 1 : 0);
        td.style.height = Math.max(0, altura) + "px";
        td.style.padding = "0";
        td.style.border = "0";
        td.style.lineHeight = "0";

        tr.appendChild(td);

        return tr;
    }

    renderizarJanela() {
        if (!this.tbody || !this.indices) return;

        const total = this.indices.length;
        const alturaVisivel = this.scrollContainer.clientHeight || 500;
        const scrollTop = this.scrollContainer.scrollTop;

        let inicio = Math.max(0, Math.floor(scrollTop / this.rowHeight) - this.buffer);
        let fim = Math.min(total, Math.ceil((scrollTop + alturaVisivel) / this.rowHeight) + this.buffer);

        const fragment = document.createDocumentFragment();

        if (inicio > 0) {
            fragment.appendChild(this.criarEspacador(inicio * this.rowHeight));
        }

        for (let pos = inicio; pos < fim; pos++) {
            const indiceDado = this.indices[pos];
            const linha = this.dados[indiceDado];

            const tr = document.createElement("tr");
            tr.className = "dados";
            tr.dataset.dataIndex = indiceDado;
            tr.dataset.displayIndex = pos;
            tr.style.height = this.rowHeight + "px";

            tr.ondblclick = () => {
                this.options.on_row_dbl_click( this,  tr, this.columns, this.columns_types );
            };

            const tdRownum = tr.insertCell();
            tdRownum.textContent = pos + 1;
            tdRownum.selected = false;
            tdRownum.onclick = () => this.selectRow(tdRownum);

            this.colunasSemRownum.forEach((col, idx_td) => {
                const td = tr.insertCell();
                const valor = linha?.[col] ?? "";
                const tipo = String(this.columns_types[idx_td] || "");

                td.textContent = valor;
                td.dataset.columnIndex = idx_td + 1;
                td.style.userSelect = "none";

                if (
                    this.allColumnsSelected ||
                    this.selectedColumns.has(idx_td + 1) ||
                    this.selectedCells.has(`${indiceDado}:${idx_td + 1}`)
                ) {
                    td.classList.add("th_selected");
                }

                td.onclick = (e) => this.selectCell(td, e.ctrlKey);

                if (tipo.includes("PRE") && valor !== "" && typeof id_tooltip !== "undefined") {
                    td.addEventListener("mousemove", (e) => {
                        id_tooltip.style.display = "block";
                        id_tooltip.style.left = (e.pageX + 10) + "px";
                        id_tooltip.style.top = (e.pageY + 10) + "px";

                        const pre = document.createElement("pre");
                        pre.textContent = valor;
                        id_tooltip.replaceChildren(pre);
                    });

                    td.addEventListener("mouseleave", () => {
                        id_tooltip.style.display = "none";
                    });
                }

                if (tipo.includes("LOB") && valor !== "") {
                    td.textContent = "";
                    const link = document.createElement("a");
                    link.textContent = "[LOB]";
                    link.href = "#";

                    link.onclick = (e) => {
                        e.preventDefault();
                        this.options.on_cell_view( valor, tipo );
                    };

                    td.appendChild(link);
                }
            });

            if (this.actions.length > 0) {
                const tdAcoes = tr.insertCell();

                this.actions.forEach(acao => {
                    const link = document.createElement("a");
                    link.textContent = acao.texto;
                    link.href = "#";
                    link.style.marginRight = "10px";

                    link.onclick = (e) => {
                        e.preventDefault();
                        acao.funcao(linha);
                    };

                    tdAcoes.appendChild(link);
                });
            }

            fragment.appendChild(tr);
        }

        const restantes = total - fim;

        if (restantes > 0) {
            fragment.appendChild(
                this.criarEspacador(restantes * this.rowHeight)
            );
        }

        this.tbody.replaceChildren(fragment);
    }

    atualizarIndicadorOrdenacao() {
        if (!this.headerRow) return;

        this.headerRow.querySelectorAll("th").forEach((th, idx) => {
            th.dataset.sorted = idx === this.colunaOrdenada ? "true" : "false";
        });
    }

    desenharControles() {
        if (!this.pager) return;

        this.pager.innerHTML = "";

        const filtro = document.createElement("input");
        filtro.type = "search";
        filtro.placeholder = "Filter Records...";
        filtro.setAttribute("aria-label", "Filter Records");
        filtro.style.marginRight = "8px";
        filtro.style.padding = "5px";
        filtro.style.width = "220px";
        filtro.value = this.filtroAtual;

        let timerFiltro;

        filtro.addEventListener("input", () => {
            clearTimeout(timerFiltro);

            timerFiltro = setTimeout(
                () => this.aplicarFiltro(filtro.value),
                200
            );
        });

        this.pager.appendChild(filtro);
        this.filtroInput = filtro;

        if (this.options.export) {
            ["insert", "csv", "excel", "db", "copy"].forEach((txt, i) => {
                const btn = document.createElement("button");
                btn.textContent = txt;

                if (txt === "copy") {
                    btn.onclick = () => this.copiarSelecionados();
                } else {
                    btn.onclick = () => {
                        this.options.on_export_data( this.sql, i );
                    };
                }

                this.pager.appendChild(btn);
            });
        }

        if (this.options.fetch) {
            const btnFetch = document.createElement("button");
            btnFetch.textContent = "all";

            btnFetch.onclick = () => {
                this.options.on_button_fetch();
            };

            this.pager.appendChild(btnFetch);
        }

        this.report = document.createElement("span");
        this.report.style.padding = "10px";
        this.report.style.color = "red";
        this.report.style.fontWeight = "bold";
        this.pager.appendChild(this.report);

        const info = document.createElement("span");
        info.className = "tgrid-info";
        info.style.padding = "5px 8px";
        info.style.color = "#666";
        this.pager.appendChild(info);

        this.statusInfo = info;
    }

    async aplicarFiltro(valor) {
        const token = ++this.filtroToken;

        this.filtroAtual = String(valor || "").trim().toLocaleLowerCase("pt-BR");
        const resultado = [];
        const lote = 5000;

        if (this.statusInfo) {
            this.statusInfo.textContent = "Filtrando...";
        }

        for (let inicio = 0; inicio < this.dados.length; inicio += lote) {
            if (token !== this.filtroToken) return;

            const fim = Math.min(inicio + lote, this.dados.length);

            for (let i = inicio; i < fim; i++) {
                const registro = this.dados[i];
                let encontrou = this.filtroAtual === "";

                if (!encontrou) {
                    for (const coluna of this.colunasSemRownum) {
                        const conteudo = String(registro?.[coluna] ?? "").toLocaleLowerCase("pt-BR");

                        if (conteudo.includes(this.filtroAtual)) {
                            encontrou = true;
                            break;
                        }
                    }
                }

                if (encontrou) resultado.push(i);
            }

            await new Promise(resolve => setTimeout(resolve, 0));
        }

        if (token !== this.filtroToken) return;

        this.indices = resultado;

        if (this.colunaOrdenada > 0) {
            const coluna = this.columns[this.colunaOrdenada];
            const tipo = String(this.columns_types[this.colunaOrdenada - 1] || "string").toLowerCase();
            const direcao = this.order_type === 0 ? 1 : -1;

            this.indices.sort((ia, ib) => {
                let a = this.dados[ia]?.[coluna];
                let b = this.dados[ib]?.[coluna];

                if (a == null && b == null) return 0;
                if (a == null) return 1;
                if (b == null) return -1;

                if (tipo === "number") {
                    return direcao * (Number(a) - Number(b));
                }

                if (tipo === "date") {
                    return direcao * (
                        this.toTimestamp(a) - this.toTimestamp(b)
                    );
                }

                return direcao * String(a).localeCompare(
                    String(b),
                    "pt-BR",
                    { sensitivity: "base", numeric: true }
                );
            });
        }

        this.scrollContainer.scrollTop = 0;
        this.renderizarJanela();
        this.atualizarStatus();
    }

    atualizarStatus() {
        if (this.statusInfo) {
            this.statusInfo.textContent =
                `${this.indices.length.toLocaleString("pt-BR")} records from ` +
                `${this.dados.length.toLocaleString("pt-BR")}`;
        }
    }

    prepareControl() {
        let selecting = false;
        let startCell = null;

        const selectRange = (cell1, cell2) => {
            const r1 = Number(cell1.parentElement.dataset.displayIndex);
            const c1 = cell1.cellIndex;
            const r2 = Number(cell2.parentElement.dataset.displayIndex);
            const c2 = cell2.cellIndex;

            const minR = Math.min(r1, r2);
            const maxR = Math.max(r1, r2);
            const minC = Math.min(c1, c2);
            const maxC = Math.max(c1, c2);

            this.tbody.querySelectorAll("tr.dados").forEach(row => {
                const rowIndex = Number(row.dataset.displayIndex);

                if (rowIndex < minR || rowIndex > maxR) return;

                for (let c = minC; c <= maxC; c++) {
                    const cell = row.cells[c];

                    if (cell) {
                        cell.classList.add("th_selected");

                        if (c > 0) {
                            this.selectedCells.add(
                                `${row.dataset.dataIndex}:${c}`
                            );
                        }
                    }
                }
            });

            this.generateStats();
        };

        this.tabela.addEventListener("mousedown", (e) => {
            const td = e.target.closest("td");

            if (!td || !td.parentElement.classList.contains("dados")) return;
            if (td.cellIndex === 0) return;

            selecting = true;
            startCell = td;

            td.classList.add("th_selected");

            e.preventDefault();
            this.tabela.focus();
        });

        document.addEventListener("mousemove", (e) => {
            if (!selecting) return;

            this.selectColumn(-1, null);

            const el = document.elementFromPoint(e.clientX, e.clientY);
            const td = el?.closest("td");

            if (
                !td ||
                !this.tabela.contains(td) ||
                !td.parentElement.classList.contains("dados")
            ) return;

            selectRange(startCell, td);
        });

        document.addEventListener("mouseup", () => {
            selecting = false;
            startCell = null;
        });

        this.tabela.tabIndex = 0;

        this.tabela.addEventListener("keydown", (e) => {
            if (e.ctrlKey && e.key.toLowerCase() === "c") {
                e.preventDefault();
                this.copiarSelecionados();
            }
        });
    }

    generateStats() {
        if (!this.report) return;

        this.report.textContent = "";

        if (
            !this.allColumnsSelected &&
            this.selectedColumns.size === 1 &&
            this.selectedCells.size === 0
        ) {
            const coluna = Array.from(this.selectedColumns)[0];
            const nome = this.colunasSemRownum[coluna - 1];
            const valores = [];

            for (const indice of this.indices) {
                const valor = Number(this.dados[indice]?.[nome]);

                if (Number.isNaN(valor)) return;

                valores.push(valor);
            }

            if (valores.length) {
                const soma = valores.reduce((a, b) => a + b, 0);

                const minMax = valores.reduce(
                    (acc, valor) => ({
                        min: Math.min(acc.min, valor),
                        max: Math.max(acc.max, valor)
                    }),
                    { min: Infinity, max: -Infinity }
                );

                this.report.textContent =
                    ` [ sum=${soma} min=${minMax.min} max=${minMax.max} count=${valores.length} ] `;
            }

            return;
        }

        if (
            this.allColumnsSelected ||
            this.selectedColumns.size > 1 ||
            this.selectedCells.size === 0
        ) return;

        const selecionados = Array.from(this.selectedCells, chave => chave.split(":"));

        const coluna = Number(selecionados[0][1]);

        if (!selecionados.every(item => Number(item[1]) === coluna)) return;

        const nomeColuna = this.colunasSemRownum[coluna - 1];
        const valores = [];

        for (const [indiceDado] of selecionados) {
            const valor = Number(this.dados[Number(indiceDado)]?.[nomeColuna]);

            if (Number.isNaN(valor)) return;

            valores.push(valor);
        }

        if (!valores.length) return;

        const soma = valores.reduce((a, b) => a + b, 0);

        const minMax = valores.reduce(
            (acc, valor) => ({
                min: Math.min(acc.min, valor),
                max: Math.max(acc.max, valor)
            }),
            { min: Infinity, max: -Infinity }
        );

        this.report.textContent = ` [ sum=${soma} min=${minMax.min} max=${minMax.max} count=${valores.length} ] `;
    }

    getRowData(tr) {
        if (!tr) return null;
        const indice = Number(tr.dataset.dataIndex);
        if (!Number.isInteger(indice) || indice < 0) return null;
        return this.dados[indice] ?? null;
    }


    setColumnValue(td, valor) {
        if (!td) return false;
        const tr = td.closest("tr.dados");
        if (!tr) return false;
        const indice = Number(tr.dataset.dataIndex);
        const colunaIndex = Number(td.dataset.columnIndex);
        const coluna = this.colunasSemRownum[colunaIndex - 1];

        if (!Number.isInteger(indice) || !coluna) return false;

        this.dados[indice][coluna] = valor;
        if (this.columns_types[colunaIndex - 1].includes("LOB") == false) {
            td.innerText = valor ?? "";
        }
        return true;
    }
}
