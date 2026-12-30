var appState = {};

function base64ToString(base64) {
    const bytes = Uint8Array.from(atob(base64), c => c.charCodeAt(0));
    return new TextDecoder("utf-8").decode(bytes);
}

function stringToBase64(texto) {
    const bytes = new TextEncoder().encode(texto);
    return btoa(String.fromCharCode(...bytes));
}


function detectMimeType(base64) {
    // Remove o prefixo caso seja um Data URI
    base64 = base64.replace(/^data:.*;base64,/, "");

    // Decodifica apenas o início
    const bytes = Uint8Array.from(atob(base64.substring(0, 64)), c => c.charCodeAt(0));

    // PDF
    if (bytes.length >= 4 &&
        bytes[0] === 0x25 &&
        bytes[1] === 0x50 &&
        bytes[2] === 0x44 &&
        bytes[3] === 0x46)
        return "application/pdf";

    // PNG
    if (bytes.length >= 8 &&
        bytes[0] === 0x89 &&
        bytes[1] === 0x50 &&
        bytes[2] === 0x4E &&
        bytes[3] === 0x47 &&
        bytes[4] === 0x0D &&
        bytes[5] === 0x0A &&
        bytes[6] === 0x1A &&
        bytes[7] === 0x0A)
        return "image/png";

    // JPEG
    if (bytes.length >= 3 &&
        bytes[0] === 0xFF &&
        bytes[1] === 0xD8 &&
        bytes[2] === 0xFF)
        return "image/jpeg";

    // GIF
    if (bytes.length >= 6) {
        const s = String.fromCharCode(...bytes.slice(0, 6));
        if (s === "GIF87a" || s === "GIF89a")
            return "image/gif";
    }

    // BMP
    if (bytes.length >= 2 &&
        bytes[0] === 0x42 &&
        bytes[1] === 0x4D)
        return "image/bmp";

    // TIFF
    if (bytes.length >= 4 &&
        (
            (bytes[0] === 0x49 && bytes[1] === 0x49 &&
                bytes[2] === 0x2A && bytes[3] === 0x00)
            ||
            (bytes[0] === 0x4D && bytes[1] === 0x4D &&
                bytes[2] === 0x00 && bytes[3] === 0x2A)
        ))
        return "image/tiff";

    // ZIP / DOCX / XLSX / PPTX / ODT / JAR...
    if (bytes.length >= 4 &&
        bytes[0] === 0x50 &&
        bytes[1] === 0x4B &&
        bytes[2] === 0x03 &&
        bytes[3] === 0x04)
        return "application/zip";

    // RAR
    if (bytes.length >= 6 &&
        bytes[0] === 0x52 &&
        bytes[1] === 0x61 &&
        bytes[2] === 0x72 &&
        bytes[3] === 0x21)
        return "application/vnd.rar";

    // 7Z
    if (bytes.length >= 6 &&
        bytes[0] === 0x37 &&
        bytes[1] === 0x7A &&
        bytes[2] === 0xBC &&
        bytes[3] === 0xAF)
        return "application/x-7z-compressed";

    // XML
    if (bytes.length >= 5) {
        const s = String.fromCharCode(...bytes.slice(0, 5));
        if (s === "<?xml")
            return "application/xml";
    }

    return "text/plain";
}


function playBip() {
    if (id_preferences_bip.value == '1') {
        const ctx = new AudioContext();

        [600, 900].forEach((freq, i) => {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();

            osc.frequency.value = freq;
            osc.connect(gain);
            gain.connect(ctx.destination);

            osc.start(ctx.currentTime + i * 0.15);
            osc.stop(ctx.currentTime + i * 0.15 + 0.1);
        });
    }
}


function downloadString(conteudo, nomeArquivo = "arquivo.txt") {
    const blob = new Blob([conteudo], { type: "text/plain;charset=utf-8" });

    const url = URL.createObjectURL(blob);

    const a = document.createElement("a");
    a.href = url;
    a.download = nomeArquivo;

    document.body.appendChild(a);
    a.click();

    document.body.removeChild(a);
    URL.revokeObjectURL(url);
}



function configureTheme() {
    let theme = id_preferences_monaco_theme.value;
    let edt = theme == "style-plsql.css" ? 'vs' : 'vs-dark';
    id_theme_css.href = '/css/' + theme;
    appState.editorSQL.updateOptions({ theme: edt, fontSize: id_preferences_fontsize.value });
}


function copyToClip(texto) {
    const textarea = document.createElement("textarea");
    textarea.value = texto.trim();
    textarea.style.position = "fixed"; // evita scroll
    textarea.style.opacity = "0";
    document.body.appendChild(textarea);
    textarea.focus();
    textarea.select();
    document.execCommand("copy");
    document.body.removeChild(textarea);
}


function toSingleTable(dat) {
    const table = document.createElement("table");
    for (const [key, value] of Object.entries(dat)) {
        const tr = document.createElement("tr");
        const tdKey = document.createElement("td");
        tdKey.textContent = key;
        const tdValue = document.createElement("td");
        const pre = document.createElement("pre");
        vvv = value == null ? "" : String(value);

        if ( key.includes("@") ) {
            pre.innerText = vvv;
        } else {
            pre.innerHTML = vvv;
        }

        tdValue.appendChild(pre);
        tr.appendChild(tdKey);
        tr.appendChild(tdValue);
        table.appendChild(tr);
    }
    return table.outerHTML;
}


function showMemoArea(content) {
    if (content == '@grid') {
        id_dbms_output.style.display = 'none';
        id_grid_dados.style.display = 'block';
        id_grid_dados.parentElement.style.display = 'block';
        id_grid_dados_pager.style.display = 'block';
    } else {
        id_dbms_output.style.display = 'block';
        id_grid_dados.style.display = 'none';
        id_grid_dados.parentElement.style.display = 'none';
        id_grid_dados_pager.style.display = 'none';
        id_dbms_output_data.innerHTML = content;
    }
}


function showTab(btn) {
    let bloco = btn.parentNode.parentNode;
    bloco.querySelectorAll('.tab-content').forEach(t => t.classList.toggle('active', t.dataset.tab === btn.dataset.tab));
    bloco.querySelectorAll('.tab-btn').forEach(t => t.classList.toggle('active', t === btn));
    btn.classList.add('active');
}


function showCellValue(valor, tipo) {
    js_window_popup("[ VIEW CELL ]", valor, tipo.includes("BLOB") ? "BLOB" : "CODE");
    showCellValueIndex++;
}


function toChar(date, mask = 'DD/MM/YYYY HH24:MI:SS') {
    const pad = n => String(n).padStart(2, '0');
    return mask
        .replace('DD', pad(date.getDate()))
        .replace('MM', pad(date.getMonth() + 1))
        .replace('YYYY', date.getFullYear())
        .replace('HH24', pad(date.getHours()))
        .replace('MI', pad(date.getMinutes()))
        .replace('SS', pad(date.getSeconds()));
}

function generateAlias(nomeTabela) {
    nomeTabela = nomeTabela.trim().toUpperCase();

    // Caso tenha _
    if (nomeTabela.includes("_")) {
        return nomeTabela
            .split("_")
            .map(p => p[0])
            .join("")
            .substring(0, 4)
            .toLowerCase();
    }

    // Sem _
    let primeira = nomeTabela[0];

    // Remove vogais, mas mantém a primeira letra
    let resto = nomeTabela
        .substring(1)
        .replace(/[AEIOU]/g, "");

    let alias = (primeira + resto)
        .substring(0, 4);

    // Se ficou pequeno, completa com o nome original
    if (alias.length < 3) {
        alias = nomeTabela.substring(0, 4);
    }

    return alias.toLowerCase();
}


function changeIconStatus(running = null) {
    xx = document.getElementById("id_login_database");

    if (xx == null || xx == undefined) {
        return;
    }

    let idx = id_login_database.selectedIndex;
    let text = idx >= 0 ? id_login_database.options[idx].innerText : "";
    let caption = idx >= 0 ? id_login_username.value + "@" + text : "";
    let caption_extra = "";
    if (id_login_direct.selectedIndex == 1) {
        caption_extra = " (user_exec)";
    }

    if (running == null) {
        document.title = "🔵 - AlgarSQL";
        id_menu_db.innerHTML = "";
        id_tree_obj.innerHTML = '';
        return;
    }
    document.title = (running ? "🔴" : "🔵") + " " + caption + caption_extra;
    id_menu_db.innerHTML = caption + caption_extra;
}



/*
    ==========================================================================================------------------------------------ 
    comment: Funcao generica para realizar requisicoes AJAX ao servidor, com tratamento de sucesso e erro.
    ==========================================================================================------------------------------------
*/

function postRequest(url, dataBody, jsAction = null, jsError = null, usingHeader = true) {
    var options = {
        method: "POST",
        headers: {
            "Content-Type": "application/x-www-form-urlencoded",
            "X-Tab-ID": appState.session_id
        },
        body: new URLSearchParams(dataBody)
    };

    if (usingHeader == false) {
        options = {
            method: "POST",
            headers: {
                "X-Tab-ID": appState.session_id
            },
            body: dataBody
        };
    }

    fetch(url, options)
        .then(response => {
            if (response.status === 401) {
                window.location.href = "/login";
                return;
            }

            if (!response.ok) {
                throw new Error(response.statusText);
            }
            return response.json();
        })
        .then(a => {
            if (a == null) {
                return;
            }

            if (jsAction !== null) {
                jsAction(a);
            }
        })
        .catch(error => {
            if (jsError !== null) {
                jsError(error);
            } else {
                alert(error);
            }
        });
}


function postRequestPromise(url, dataBody, usingHeader = true) {
    return new Promise((resolve, reject) => {
        postRequest(url, dataBody, resolve, reject, usingHeader);
    });
}

/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à execução de threads no servidor para operações longas, como o CSV Completer, 
    e para verificar o status dessas operações.
    ==========================================================================================------------------------------------
*/

function js_global_thread_status_text(id_logger_text, value) {
    if (id_logger_text.tagName === "TEXTAREA") {
        id_logger_text.value = value;
    } else {
        id_logger_text.innerHTML = value;
    }
}


function js_global_thread_status(id_logger, id_logger_text) {

    if (id_logger.style.display !== "flex") {
        postRequest("/th_stop", {}, function (aa) {
            js_global_thread_status_text(id_logger_text, aa.status_msg);
        });
        return;
    }

    postRequest("/th_status", { _: Date.now() }, function (a) {
        js_global_thread_status_text(id_logger_text, a.status_msg);

        if (a.status_code != 0) {
            setTimeout(() => {
                js_global_thread_status(id_logger, id_logger_text);
            }, 2000);
        }
    });
}

/*
    ==========================================================================================------------------------------------
*/

async function js_download(f) {
    try {
        const formData = new FormData();

        document.body.style.cursor = "wait";
        formData.append("filename", f);


        const response = await fetch("/download", {
            method: "POST",
            headers: {
                "Content-Type": "application/x-www-form-urlencoded"
            },
            body: new URLSearchParams(formData)
        });

        if (!response.ok) {
            throw new Error("Erro no download");
        }

        // Nome do arquivo vindo do Flask
        const disposition = response.headers.get("Content-Disposition");
        let filename = "download";

        if (disposition && disposition.includes("filename=")) {
            filename = disposition.split("filename=")[1].replace(/"/g, "");
        }

        const blob = await response.blob();

        const url = window.URL.createObjectURL(blob);
        const a = document.createElement("a");

        a.href = url;
        a.download = filename;

        document.body.appendChild(a);
        a.click();

        a.remove();
        window.URL.revokeObjectURL(url);

    } catch (e) {
        console.error(e);
        alert("Erro ao baixar arquivo");
    } finally {
        document.body.style.cursor = "default";
    }
}


function js_tree_login_saved(x) {
    d = x.getAttribute("nodeInfo").split("/");
    id_login_database.selectedIndex = Array.from(id_login_database.options).findIndex(opt => opt.text === d[2]);
    id_login_username.value = d[0].split("|")[1];
    id_login_password.value = d[1];
}


function get_sql_editor_on_cursor(text_full, offset) {
    function tokenize(text) {
        const tokens = [];
        let i = 0;

        let inString = false;
        let inLineComment = false;
        let inBlockComment = false;

        while (i < text.length) {
            const c = text[i];
            const next = text[i + 1];

            // comentários
            if (inLineComment) {
                if (c === '\n') inLineComment = false;
                i++;
                continue;
            }

            if (inBlockComment) {
                if (c === '*' && next === '/') {
                    inBlockComment = false;
                    i += 2;
                    continue;
                }
                i++;
                continue;
            }

            if (!inString && c === '-' && next === '-') {
                inLineComment = true;
                i += 2;
                continue;
            }

            if (!inString && c === '/' && next === '*') {
                inBlockComment = true;
                i += 2;
                continue;
            }

            // string
            if (c === "'") {
                if (inString && next === "'") {
                    i += 2;
                    continue;
                }
                inString = !inString;
                i++;
                continue;
            }

            if (inString) {
                i++;
                continue;
            }

            // tokens relevantes
            if (/[a-zA-Z]/.test(c)) {
                let start = i;
                while (/[a-zA-Z_]/.test(text[i])) i++;
                tokens.push({
                    type: "word",
                    value: text.slice(start, i).toUpperCase(),
                    pos: start
                });
                continue;
            }

            if (c === ';') {
                tokens.push({ type: "symbol", value: c, pos: i });
            }

            i++;
        }

        return tokens;
    }
    var text = text_full + "\n;";
    const tokens = tokenize(text);

    let blockLevel = 0;
    let start = 0;
    let end = text.length;

    for (let t of tokens) {
        if (t.pos > offset) break;

        if (t.type === "word") {
            if (t.value === "BEGIN" || t.value === "DECLARE") {
                if (blockLevel === 0) start = t.pos;
                blockLevel++;
            }

            if (t.value === "END") {
                blockLevel = Math.max(0, blockLevel - 1);
            }
        }

        if (t.type === "symbol" && t.value === ';') {
            if (blockLevel === 0) {
                start = t.pos + 1;
            }
        }
    }

    blockLevel = 0;

    for (let t of tokens) {
        if (t.pos < offset) continue;

        if (t.type === "word") {
            if (t.value === "BEGIN" || t.value === "DECLARE") {
                blockLevel++;
            }

            if (t.value === "END") {
                blockLevel = Math.max(0, blockLevel - 1);
            }
        }

        if (t.type === "symbol") {
            if (t.value === ';' && blockLevel === 0) {
                end = t.pos;
                break;
            }
        }
    }

    return text.substring(start, end).trim();
}



function get_sql_editor_portion() {
    var editor = appState.editorSQL;

    const model = editor.getModel();
    const position = editor.getPosition();
    const offset = model.getOffsetAt(position);

    return get_sql_editor_on_cursor(appState.editorSQL.getValue(), offset - 1);
}


function get_sql_editor() {
    if (id_div_compiler.style.display == 'flex') {
        return appState.editorSQL.getValue();
    }

    const selection = appState.editorSQL.getSelection();
    const selectedText = appState.editorSQL.getModel().getValueInRange(selection);
    let finalText = selectedText;

    if (!selectedText) {
        finalText = get_sql_editor_portion();
    }
    return finalText;
}




function js_export_to_file(sql, type) {
    table_name = "";
    if (type == 0) {
        table_name = prompt("Table Name", "table_name");
    }

    id_message_box_form.style.display = "flex";
    id_message_box_text.innerHTML = "Exporting...";

    var formData = {
        action: "export_to_file",
        type: type,
        table_name: table_name,
        sql: sql
    };

    postRequest("/db_execute", formData, function (a) {
        js_global_thread_status(id_message_box_form, id_message_box_text);
    });
}



function js_format_plsql() {
    const selection = appState.editorSQL.getSelection();
    const selectedText = appState.editorSQL.getModel().getValueInRange(selection);

    if (!selectedText) {
        alert("Select the PL/SQL code to format.");
        return;
    }

    postRequest("/format_plsql", { "code": selectedText }, function (a) {
        appState.editorSQL.executeEdits("", [
            {
                range: selection,
                text: a.newcode
            }
        ]);
    });
}
/*
    ==========================================================================================------------------------------------
    comment: Funcoes para tela de ediçao de objetos
    ==========================================================================================------------------------------------
*/

function js_editor_mode_close() {
    id_div_compiler.style.display = 'none';
    id_div_compiler_spec.style.display = 'none';
    appState.editorSQL.setValue("select * from dual");
}

function js_editor_mode_goto() {
    if (id_div_compiler_spec.innerText == 'body') {
        id_div_compiler_spec.spec = appState.editorSQL.getValue();
        id_div_compiler_spec.specVS = appState.editorSQL.saveViewState();
        id_div_compiler_spec.innerText = 'spec';
        appState.editorSQL.setValue(id_div_compiler_spec.body);
        appState.editorSQL.restoreViewState(id_div_compiler_spec.bodyVS);

    } else {
        id_div_compiler_spec.body = appState.editorSQL.getValue();
        id_div_compiler_spec.bodyVS = appState.editorSQL.saveViewState();
        id_div_compiler_spec.innerText = 'body';
        appState.editorSQL.setValue(id_div_compiler_spec.spec)
        appState.editorSQL.restoreViewState(id_div_compiler_spec.specVS);
    }
    appState.editorSQL.focus();
}


function js_editor_mode_open(object_name) {
    changeIconStatus(true);
    postRequest("/db_execute", { "action": "ddl", "object_name": object_name }, function (a) {
        if (a.status_code != 0) {
            alert(a.status_msg);
            return;
        }

        var code = a.ddl.split("<end_package_spec>");
        appState.editorSQL.setValue(code[0].trim());
        if (code.length > 1) {
            id_div_compiler_spec.style.display = 'flex';
            id_div_compiler_spec.innerText = 'body';
            id_div_compiler_spec.spec = code[0].trim();
            id_div_compiler_spec.body = code[1].trim();
            id_div_compiler_spec.specVS = null;
            id_div_compiler_spec.bodyVS = null;
        }

        id_div_compiler.style.display = 'flex';
        changeIconStatus(false);
        id_find_object_form.style.display = "none";
    });
}





/*
    ==========================================================================================------------------------------------
    comment: Funções específicas do workdata
    ==========================================================================================------------------------------------
*/


async function js_workdata_csv_to_sql_populate() {
    const input = document.getElementById("id_workdata_csv_to_sql_filename");
    const file = input.files[0];
    const formData = new FormData();
    formData.append("action", "csv_to_sql");
    formData.append("firstLineTitles", id_workdata_csv_to_sql_options.value);
    formData.append("file_data", file);

    postRequest("/db_execute", formData, function (a) {
        if (a.status_code != 0) {
            alert(a.status_msg);
        } else {
            js_db_status(in_transaction = true);
            js_global_thread_status(id_workdata_form, id_workdata_csv_to_sql_query);
        }
    }, null, false);
}


function js_workdata_import_populate() {
    if (confirm('Populate workdata model with this query?')) {
        postRequest("/db_execute", { "action": "workdata_import", "sql": id_workdata_import_query.value },
            function (a) {
                if (a.status_code != 0) {
                    alert(a.status_msg);
                } else {
                    js_db_status(in_transaction = true);
                    js_global_thread_status(id_workdata_form, id_workdata_import_status);
                }
            }
        );
    }
}

function js_workdata_import_view() {
    postRequest("/config_workdata_load", {}, function (a) {
        appState.grid_workdata_import.setContent(
            a.data,
            a.columns,
            a.columns_types,
            100,
            []
        );
    }, null, false);
}

async function js_workdata_csv_completer_execute() {
    const input = document.getElementById("id_workdata_csv_completer_filename");
    const file = input.files[0];
    const formData = new FormData();
    formData.append("action", "csv_completer");
    formData.append("file_data", file);
    formData.append("file_name", file.name);
    formData.append("sql", id_workdata_csv_completer_query.value);
    formData.append("first_line_titles", id_workdata_csv_completer_options.value);

    postRequest("/db_execute", formData, function (a) {
        js_db_status(in_transaction = true);
        js_global_thread_status(id_workdata_form, id_workdata_csv_completer_status);
    }, null, false);
}




function js_workdata_form() {
    id_workdata_form.style.display = "flex";
}



/*
    ==========================================================================================------------------------------------
    comment: Função para abrir um template SQL salvo, permitindo ao usuário selecionar um arquivo de template e carregar seu conteúdo no editor SQL.
    ==========================================================================================-------------------------------------
*/

function js_template_save_opened() {
    if (id_menu_template_name.innerText != "") {
        postRequest("/template", {
            "action": "save",
            "name": id_menu_template_name.innerText,
            "value": appState.editorSQL.getValue()
        },
            function (a) { }
        );
    }
}


function js_template_close() {
    if (confirm("Are you sure you want to close this template?")) {
        id_menu_template_name.innerText = "";
        appState.editorSQL.setValue("select * from dual");
    }
}

function js_templates_open_item(x) {
    if ( confirm("Open Template in " + (id_preferences_templates_newtab.value == '1' ? "new" : "current" ) + " Window?") ) { 
        postRequest("/template", { "action": "open", "name": x.getAttribute("nodeInfo") }, function (a) {
            if ( id_preferences_templates_newtab.value == '1' ) {
                appState.tmp_template_name = x.getAttribute("nodeInfo");
                appState.tmp_template_code = a.code;
                window.open("/?template");
            } else {
                id_menu_template_name.innerText = x.getAttribute("nodeInfo");
                appState.editorSQL.setValue(a.code);
            }
        });
    }
}

function js_template_load(node_filter = null) {
    postRequest("/template", { "action": "load" }, function (a) {
        id_tree_obj.innerHTML = appState.tree_templates.montaArvoreDados(a.templates);

        appState.tree_templates.goToNode(node_filter);

        appState.tree_templates.preparePopupMenu(id_tree_obj, id_popup_template, function (acao, tobj) {
            var info = tobj.getAttribute("nodeInfo");
            var type = tobj.getAttribute("nodeType");
            var newName = "-";
            var dat = info.split("|");
            var no_to_find = info;

            if (type == "FILE") {
                no_to_find = tobj.parentElement.parentElement.parentElement.querySelector("a[nodeType='FOLDER']").getAttribute("nodeInfo");
            }

            if (acao == "rename") {
                newName = prompt("New Name", dat.at(-1));
                if (!newName) {
                    return;
                }
                dat[dat.length - 1] = newName;
            }
            if (acao == "newfile") {
                newName = prompt("New File", "newfile.sql");
                if (!newName) {
                    return;
                }
                dat.push(newName);
            }
            newName = dat.join("|");

            if (acao == "moveto") {
                newName = prompt("Move to:", info);
                if (!newName) {
                    return;
                }
                no_to_find = newName;
                acao = "rename";
            }

            postRequest("/template", { "action": acao, "name": info, "type": type, "new_name": newName, "value": appState.editorSQL.getValue() }, function (a) {
                alert(a.status_msg);
                js_template_load(no_to_find);
            });
        });
    });
}

/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à funcionalidade de "Find Object", que permite a
    o usuário buscar objetos no banco de dados por nome.
    ==========================================================================================------------------------------------
*/


function js_find_object_execute() {
    id_find_object_grid.innerHTML = '';
    postRequest("/db_execute", { "action": "findobj", "object_name": id_find_object_name.value, "code_text": id_find_code_text.value }, function (a) {
        if (a.status_code != 0) {
            alert(a.status_msg);
            return;
        }
        appState.grid_find_objects.setContent(
            a.data,
            a.columns,
            a.columns_types,
            100,
            [
                { texto: 'DDL', funcao: function (item) { js_ddl_view(item.OWNER + '...' + item.OBJECT_TYPE + '...' + item.OBJECT_NAME); } },
                { texto: 'edit', funcao: function (item) { js_editor_mode_open(item.OWNER + '...' + item.OBJECT_TYPE + '...' + item.OBJECT_NAME); } },
                { texto: 'export', funcao: function (item) { js_ddl_view(item.OWNER + '...' + item.OBJECT_TYPE + '...' + item.OBJECT_NAME, true); } }
            ]
        );
    });
}


function js_find_object_form() {
    id_find_object_form.style.display = "flex";
}



/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à visualização de sessões ativas no banco de dados, 
    permitindo ao usuário monitorar e gerenciar as conexões.
    ==========================================================================================------------------------------------
*/

function js_view_sessions_execute() {
    id_view_sessions_grid.innerHTML = '';
    postRequest("/db_execute", { "action": "view_sessions", "status": id_view_sessions_status.value }, function (a) {
        appState.grid_view_sessions.setContent(
            a.data,
            a.columns,
            a.columns_types,
            100
        );
    });
}


function js_view_sessions_form() {
    id_view_sessions_form.style.display = "flex";
}

/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas ao recurso de "Recall SQL", que permite ao usuário 
    visualizar e gerenciar consultas SQL previamente executadas.
    ==========================================================================================------------------------------------
*/

function js_recall_sql_execute() {
    id_recall_sql_grid.innerHTML = '';
    postRequest("/config_recall", { "database": id_recall_sql_database.value, "text": id_recall_sql_text.value }, function (a) {
        appState.grid_recall_sql.setContent(
            a.data,
            a.columns,
            a.columns_types,
            100,
            [
                {
                    texto: 'copy',
                    funcao: function (item) {
                        copyToClip(item.SQL);
                        alert('Copied to Clipboard!');
                    }
                }
            ]
        );
        appState.grid_recall_sql.columns_types[2] = 'PRE';
    });
}

function js_recall_sql_form() {
    id_recall_sql_form.style.display = "flex";
}



/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à configuração de preferências do usuário, 
    como diretórios de templates e arquivos de configuração,
    ==========================================================================================------------------------------------
*/


async function js_preferences_import_scripts() {
    const arquivos = document.getElementById("id_preferences_arquivos").files;

    const formData = new FormData();

    for (const arquivo of arquivos) {
        formData.append("arquivos", arquivo);
        formData.append("caminhos", arquivo.webkitRelativePath);
    }

    const resposta = await fetch("/uploadLocalFiles", {
        method: "POST",
        body: formData
    });

    const texto = await resposta.text();

    alert(texto);
    document.getElementById("id_preferences_arquivos").value = "";
    js_template_load();
}

function js_preferences_popup_text(div, t) {
    const icon = div.querySelector('.popup-icon');
    div.innerHTML = '';
    div.appendChild(icon);
    div.appendChild(document.createTextNode(t));
}

async function js_preferences_load() {
    const a = await postRequestPromise("/config_get", {});
    id_preferences_tns.value = a.tns;
    id_preferences_tns_saved.value = a.tnsSaved;
    id_preferences_monaco_theme.value = a.monacoTheme;
    id_preferences_fontsize.value = a.monacoFontSize;
    id_preferences_bip.value = a.bip;
    id_preferences_templates_newtab.value = a.templateNewTab;
    configureTheme();
}

async function js_preferences_popup(e) {
    x = e.dataset.action;

    if ( e.hasAttribute('data-hide-menu') ) {
        id_popup_preferences.style.display = "none";
    }

    if ( x == "preferences") {
        js_preferences_load();
        id_preferences_form.style.display = "flex";
        const dados = await postRequestPromise("/listarArquivosDownload", {});
        appState.grid_preferences_myfiles.setContent(
            dados.data,
            ["NAME", "SIZE", "DATE"],
            ["VARCHAR", "NUMBER", "DATETIME"],
            100,
            [{ texto: 'download', funcao: function (item) { js_download(item.NAME); } }]
        );
    }

    if ( x == "to-lower" || x == "to-upper") {
        const selection = appState.editorSQL.getSelection();
        if (selection.isEmpty()) return;
        const text = appState.editorSQL.getModel().getValueInRange(selection);
        appState.editorSQL.executeEdits(x, [{
            range: selection,
            text: x == "to-upper" ? text.toUpperCase() : text.toLowerCase(),
            forceMoveMarkers: true
        }]);    
        appState.editorSQL.setSelection(selection);
    }
    if ( x == "comment") {
        appState.editorSQL.trigger("keyboard", "editor.action.blockComment");
    }
    if ( x == "format_sql") {
       js_format_plsql();
    }
    if ( x == "indentLines" || x == "outdentLines") {
        editor.trigger("keyboard", "editor.action." + x);   
    }    
    if ( x == "changeLanguage" ) {
        const language = appState.editorSQL.getModel().getLanguageId();
        if (language === "sql") {
            monaco.editor.setModelLanguage(appState.editorSQL.getModel(), "python");
            js_preferences_popup_text(e, "Change Language Code to SQL");
        } else {
            monaco.editor.setModelLanguage(appState.editorSQL.getModel(), "sql");
            js_preferences_popup_text(e, "Change Language Code to PYTHON");
        }      
    }    
    if ( x == "openLocalFile" ) {
        js_window_fileopen();
    }
    if ( x == "closeTemplate" ) {
        js_template_close();
    }
    if ( x == "hideTreeview" ) {
        id_sidebar_tree.style.display = id_sidebar_tree.style.display == "none" ? "block" : "none";
    }
}


function js_preferences_form(event) {
    event.stopPropagation();
    id_popup_preferences.style.display = "block";
    id_popup_preferences.style.left    = event.clientX + "px";
    id_popup_preferences.style.top     = event.clientY + "px";
}

function js_preferences_save() {
    r = {
        "tns": id_preferences_tns.value,
        "tnsSaved": id_preferences_tns_saved.value,
        "monacoTheme": id_preferences_monaco_theme.value,
        "monacoFontSize": id_preferences_fontsize.value,
        "bip": id_preferences_bip.value,
        "templateNewTab": id_preferences_templates_newtab.value
    };

    postRequest("/config_save", r, function (a) {
        id_preferences_form.style.display = "none";
        configureTheme();
        appState.config_loaded = false;
    });
}

/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à atualização da árvore de objetos do banco de dados,
    permitindo ao usuário visualizar e interagir com os objetos disponíveis.
    ==========================================================================================------------------------------------
*/

function js_tree_db_load() {
    if (appState.object_dbtree == null || appState.object_dbtree == "") {
        appState.object_dbtree = 'No Connection Found';
    }

    id_tree_obj.innerHTML = appState.object_dbtree;
}


/*
    ==========================================================================================------------------------------------
    comment: Login e Logoff
    ==========================================================================================------------------------------------
*/


function js_connection_kill_sessions() {
    postRequest("/db_execute", { "action": "db_get_my_user", "alias": id_login_database.options[id_login_database.selectedIndex].innerText }, function (a) {
        if (a.status_msg.startsWith("ERROR")) {
            alert(a.status_msg);
        } else {
            user_database = a.status_msg + "@" + id_login_database.options[id_login_database.selectedIndex].innerText;

            if (confirm("Kill All Sessions to user " + user_database + "?")) {
                postRequest("/db_execute", { "action": "db_kill_sessions", "username": id_login_username.value, "tns": id_login_database.value }, function (a) {
                    js_window_popup('Kill-Sessions: ' + user_database, a.status_msg);
                });
            }
        }
    });
}


function js_connection_change_password() {
    postRequest("/db_execute", { "action": "db_get_my_user", "alias": id_login_database.options[id_login_database.selectedIndex].innerText }, function (a) {
        if (a.status_msg.startsWith("ERROR")) {
            alert(a.status_msg);
        } else {
            if (confirm("Change password for user " + a.status_msg + "@" + id_login_database.options[id_login_database.selectedIndex].innerText + "?")) {
                postRequest("/db_execute", { "action": "db_change_password", "tns": id_login_database.value, "username": a.status_msg, "password": id_login_password.value }, function (a) {
                    alert(a.status_msg);
                });
            }
        }
    });
}

function js_connection_logoff() {
    postRequest("/db_execute", { "action": "logoff" }, function (a) {
        changeIconStatus();
        appState.object_dbtree = "";
        appState.object_tables = [];
        appState.object_users = [];
    });
}


function js_connection_login() {
    postRequest("/db_execute", {
        "action": "connect",
        "usr": id_login_username.value,
        "pwd": id_login_password.value,
        "tns": id_login_database.value,
        "direct": id_login_direct.value,
        "dbname": id_login_database.options[id_login_database.selectedIndex].innerText
    }, async function (a) {
        if (a.status_code == 0) {
            id_tree_obj.innerHTML = 'Searching Objects Dabatase...';

            postRequest("/db_execute", { "action": "tree_view_data" }, function (xx) {
                appState.object_dbtree = appState.tree_objects.montaArvoreDados(xx.tree);
                appState.object_tables = xx.object_tables;
                appState.object_users = xx.object_users;
                js_tree_db_load();
            });

            id_login_form.style.display = "none";
            changeIconStatus(false);
        } else {
            alert(a.status_msg);
            changeIconStatus();
        }
    });
}


function js_connection_form() {
    postRequest("/config_get", {}, function (a) {
        id_login_form.style.display = "flex";

        if (appState.config_loaded == false) {
            id_login_list_tns_saved.innerHTML = "";

            var root = '';
            var dados = '';
            var x = a.tnsSaved.split("\n");
            for (var i = 0; i < x.length; i++) {
                if (x[i].indexOf(">") >= 0) {
                    root = (x[i].split(">")[1]).trim();
                }
                if (x[i].indexOf("|") >= 0) {
                    var inf = x[i].split("|");
                    dados = dados + root + "|" + inf[0] + "/" + inf[1] + "/" + inf[2] + "\n";
                }
            }
            id_login_list_tns_saved.innerHTML = appState.tree_login.montaArvoreDados(dados);
            id_login_database.innerHTML = "";
            var x = a.tns.split("\n");
            for (var i = 0; i < x.length; i++) {
                if (x[i].includes("##") == false && x[i].indexOf("|") >= 0) {
                    nn = (x[i].split("|")[0]).trim();
                    vv = (x[i].split("|")[1]).trim();
                    id_login_database.innerHTML += "<option value=\"" + vv + "\">" + nn + "</option>";
                }
            }
            appState.config_loaded = true;
        }

    });
}



/*
    ==========================================================================================------------------------------------
    comment: Editor da Grid
    ==========================================================================================------------------------------------
*/


function js_db_grid_editrow(obj, row, columns, columns_types) {
    const container = document.getElementById('id_edit_row_grid_content');
    container.innerHTML = '';
    container.row = row;
    container.rowid = '';
    id_edit_row_bt_save.style.display = 'none';

    const registro = obj.getRowData(row);

    columns.forEach((c, idx) => {
        if (idx === 0) return;

        valor = registro[c];

        if (c.toUpperCase() == "ROWID" || c.toUpperCase() == "PK_ROWID") {
            container.rowid = valor;
            id_edit_row_bt_save.style.display = '';
        } else {
            if (columns_types[idx - 1].includes("BLOB")) {
                valor = base64ToString(valor);
            }
            const tr = document.createElement('tr');
            const td1 = document.createElement('td');
            td1.textContent = c;

            const td2 = document.createElement('td');
            const is_textarea = columns_types[idx - 1].includes("LOB") || String(valor).includes("\n");
            const input = document.createElement(is_textarea ? 'textarea' : 'input');
            input.type = 'text';
            input.id = `id_row_edit_field_${c}`;
            input.value = valor;
            input.spellcheck = false;
            td2.appendChild(input);

            const td3 = document.createElement('td');
            td3.textContent = columns_types[idx - 1];
            td3.style.color = 'red';

            tr.appendChild(td1);
            tr.appendChild(td2);
            tr.appendChild(td3);
            container.appendChild(tr);
        }
    });
    id_edit_row_grid_tablename.innerHTML = 'Edit Row: ' + id_edit_row_grid_tablename.tablename + (container.rowid == '' ? '' : ' = ' + container.rowid);
    document.getElementById('id_edit_row_grid_form').style.display = 'flex';
}

function js_db_grid_editrow_save() {
    const itens = {};
    appState.grid_query.columns.forEach((v, idx) => {
        if (idx == 0 || v == 'ROWID') return;
        valor = document.getElementById('id_row_edit_field_' + v).value;
        if (appState.grid_query.columns_types[idx - 1].includes("BLOB")) {
            valor = stringToBase64(valor);
        }
        itens[v] = valor;
        itens['@' + v] = appState.grid_query.columns_types[idx - 1];
    });

    params = {
        "action": "save_row_grid",
        "itens": JSON.stringify(itens),
        "rowid": id_edit_row_grid_content.rowid,
        "sql": appState.grid_query.sql
    };

    postRequest("/db_execute", params, function (a) {
        alert(a.status_msg);
        if (a.status_code == 0) {
            js_db_status(in_transaction = true);

            appState.grid_query.columns.forEach((v, idx) => {
                if (idx == 0 || v == 'ROWID') return;
                td = id_edit_row_grid_content.row.cells[idx];
                td_value = document.getElementById('id_row_edit_field_' + v).value;
                appState.grid_query.setColumnValue(td, td_value);
            });
        }
    });

}



/*
    ==========================================================================================------------------------------------
    comment: Funções para extracao de DDL
    ==========================================================================================------------------------------------
*/


function js_ddl_view(obj, exp = false) {
    object_name = obj;

    if (obj instanceof Element) {
        object_name = obj.getAttribute("nodeInfo").replaceAll("|", "...");
    }
    if (exp) {
        id_message_box_form.style.display = 'flex';
        id_message_box_text.innerHTML = "Saving DDL...";
    }

    postRequest("/db_execute", { "action": "ddl", "object_name": object_name }, function (a) {
        if (a.status_code != 0) {
            alert(a.status_msg);
            return;
        }
        if (exp) {
            downloadString(a.ddl, object_name + ".sql");
            id_message_box_text.innerHTML = "Downloaded Sucess...";
        } else {
            js_window_popup("DDL: " + object_name, a.ddl, "CODE");
        }
    });
}


/*
    ==========================================================================================------------------------------------
    comment: Funções de banco de dados
    ==========================================================================================------------------------------------
*/

function js_db_execute_proc() {
    obj = get_sql_editor();
    obj_l = obj.split(".");
    v_owner = "%";
    v_package_name = "%";
    v_object_name = obj;

    if (obj_l.length == 2) {
        v_owner = obj_l[0];
        v_object_name = obj_l[1];
    }

    if (obj_l.length == 3) {
        v_owner = obj_l[0];
        v_package_name = obj_l[1];
        v_object_name = obj_l[2];
    }

    params = {
        "action": "test_procedure",
        "owner": v_owner,
        "package_name": v_package_name,
        "object_name": v_object_name
    };


    postRequest("/db_execute", params, function (a) {
        js_window_popup("TEST PROCEDURE: " + obj, a.test_procedure);
    });
}

function js_db_status(in_transaction = null, in_running = null, is_connected = null) {
    if (in_transaction != null) {
        id_menu_commit.disabled = !in_transaction;
        id_menu_rollback.disabled = !in_transaction;
    }
}



function js_db_execute_py() {
    db_execute_params = {
        "action": "execute_py.start",
        "sql": appState.editorSQL.getValue()
    };
    appState.tm_elapsed.start();
    showMemoArea("Running python code...");
    changeIconStatus(true);
    postRequest("/db_execute", db_execute_params, function (a) {
        appState.tm_elapsed.stop();
        showMemoArea(a.result);
        changeIconStatus(false);
    }, function (error) {
        appState.tm_elapsed.stop();
        alert(error);
        changeIconStatus(false);
    });
}


let last_sql_executed = "";

function js_db_execute_sql() {
    js_template_save_opened();

    id_grid_dados.innerHTML = '';
    sql = get_sql_editor();

    if (sql.length < 3) {
        alert('No SQL Avalilable!');
        return;
    }

    changeIconStatus(true);
    appState.tm_elapsed.start();
    showMemoArea("Running...");

    db_execute_params = {
        "action": "execute",
        "sql": sql,
        "dbms_output_status": id_view_sessions_dbms_output.value
    };

    postRequest("/db_execute", db_execute_params, function (a) {
        appState.tm_elapsed.stop();

        last_sql_executed = sql;

        appState.last_output = toSingleTable({
            "status"  : `${a.status_code} - ${a.status_msg}`,
            "@output" : a.dbms,
            "code"    : "<a href=# onclick=js_window_last_sql()>Show Sql Executed</a>"
        });

        if (a.status_code != 0) {
            showMemoArea(appState.last_output);
            changeIconStatus(false);
            return;
        }

        if (a.sql_type == 1) {
            showMemoArea('@grid');
            id_edit_row_grid_tablename.tablename = a.for_update_table;
            appState.grid_query.setContent(a.data, a.columns, a.columns_types, 50, [], sql);
        } else {
            showMemoArea(appState.last_output);
            js_db_status(in_transaction = true);
            playBip();
        }
        changeIconStatus(false);
    }, function (error) {
        appState.tm_elapsed.stop();
        alert(error);
        changeIconStatus(false);
    });
}


function js_db_execute() {
    const language = editor.getModel().getLanguageId();
    if (language === "sql") {
        js_db_execute_sql();
    } else {
        js_db_execute_py();
    }
}

function js_db_stop() {
    postRequest("/db_execute", { "action": "stop", }, function (a) {
        changeIconStatus(false);
    }, function (error) {
        changeIconStatus(false);
    });
}


function js_db_explain() {
    postRequest("/db_execute", { "action": "explain", "sql": get_sql_editor() }, function (a) {

        if (a.status_code != 0) {
            let last_output = toSingleTable({
                "status_code": a.status_code,
                "status_msg": a.status_msg,
                "timestamp": Date()
            });
            showMemoArea(last_output);
            return;
        }
        showMemoArea(a.explain);
    });
}

function js_db_completation(type_filter, type_object) {
    return new Promise((resolve, reject) => {
        postRequest(
            "/db_execute",
            {
                action: "tab_columns",
                "type_filter": type_filter,
                "type_object": type_object
            },
            function (resp) {     // sucesso
                resolve(resp.data);
            },
            function (err) {      // erro
                reject(err);
            }
        );
    });
}


function js_db_transaction(action) {
    postRequest("/db_execute", { "action": "action", action }, function (a) {
        js_db_status(in_transaction = false);
    });
}


function js_db_describe() {
    obj = get_sql_editor();
    obj_l = obj.split(".");
    v_owner = "%";
    v_object_name = obj;

    if (obj_l.length == 2) {
        v_owner = obj_l[0];
        v_object_name = obj_l[1];
    }

    params = {
        "action": "describe",
        "object_owner": v_owner,
        "object_name": v_object_name
    };

    if (appState.object_tables.includes(v_object_name.toUpperCase())) {
        postRequest("/db_execute", params,
            function (a) {
                js_window_popup("DESCRIBE: " + obj, a.describe);
            }
        );
    } else {
        alert("Table Not Found!");
    }

}

function js_db_fetch(append = false) {
    if (append == false) {
        changeIconStatus(true);
        id_message_box_form.style.display = "flex";
    }
    else {
        if (id_message_box_form.style.display != "flex") {
            changeIconStatus(false);
            appState.grid_query.update();
            return
        }
    }

    postRequest("/db_execute", { "action": "fetch", }, function (a) {
        if (a.data.length > 0) {
            appState.grid_query.addRows(a.data);
            id_message_box_text.innerHTML = appState.grid_query.dados.length + " records fetched.";
            js_db_fetch(true);
        } else {
            changeIconStatus(false);
            id_message_box_form.style.display = "none";
            appState.grid_query.update();
        }
    }, function (error) {
        changeIconStatus(false);
    });
}





/*
    ==========================================================================================------------------------------------
    comment: Funções relacionadas à manipulação da janela do navegador, como abertura de popups, configuração de eventos 
    e integração com o editor Monaco.
    ==========================================================================================------------------------------------
*/

function js_window_create_editor_sql(sql_autostart) {
    return new Promise((resolve) => {
        require.config({
            paths: { vs: "/js/monaco/vs" }
        });

        require(["vs/editor/editor.main"], function () {

            monaco.languages.registerCompletionItemProvider('sql', {
                triggerCharacters: ['.'],
                async provideCompletionItems(model, position) {
                    const textUntilPosition = model.getValueInRange({
                        startLineNumber: position.lineNumber,
                        startColumn: 1,
                        endLineNumber: position.lineNumber,
                        endColumn: position.column
                    });

                    const match = textUntilPosition.match(/(\w+)\.$/);
                    const word_select = match ? match[1] : null;


                    if (!word_select) return { suggestions: [] };

                    let word_to_filter = "";
                    let in_list_table = appState.object_tables.includes(word_select.toUpperCase());
                    let in_list_users = appState.object_users.includes(word_select.toUpperCase());

                    if (in_list_table || in_list_users) {
                        word_to_filter = word_select;
                    } else {
                        const fullText = model.getValue();
                        x = fullText.toUpperCase().replace(/[;,\n\t.*]| SELECT /g, ' ');
                        while (x.indexOf('  ') > 0) {
                            x = x.replaceAll('  ', ' ')
                        }
                        info_a = x.split(' ');

                        for (let i = 0; i < info_a.length; i++) {
                            const info = info_a[i];

                            if (word_select.toUpperCase() === info && appState.object_tables.includes(info_a[i - 1])) {
                                in_list_table = true;
                                word_to_filter = info_a[i - 1];
                                break;
                            }
                        }
                    }
                    if (word_to_filter === "") return { suggestions: [] };

                    const columns = await js_db_completation(word_to_filter, in_list_table ? "TABLE" : "USER");

                    const suggestions = (columns || []).map(col => {

                        const n = String(col.N ?? "");
                        const o = String(col.O ?? "");
                        const i = String(col.I ?? "");

                        return {
                            label: {
                                label: n.padEnd(40, " "),
                                description: o,
                            },

                            sortText: i,

                            detail: in_list_table
                                ? "Column"
                                : "Object",

                            documentation: o,

                            kind: monaco.languages.CompletionItemKind.Variable,

                            insertText:
                                n + (
                                    in_list_table
                                        ? ""
                                        : " " + generateAlias(n)
                                )
                        };
                    });

                    return { suggestions };
                }
            });


            editor = monaco.editor.create(
                document.getElementById("editor-container"),
                {
                    value: sql_autostart ?? "SELECT * FROM cmf",
                    language: "sql",
                    theme: id_theme_css.href.includes("dark") ? "vs-dark" : "vs",
                    automaticLayout: true,
                    fontSize: id_preferences_fontsize.value,
                    minimap: { enabled: true }
                }
            );

            editor.addAction({
                id: "Recall Query",
                label: "Recall Query",
                keybindings: [monaco.KeyMod.CtrlCmd | monaco.KeyCode.KeyE],
                contextMenuGroupId: "navigation",
                contextMenuOrder: 1.5,
                run: () => js_recall_sql_form()
            });

            editor.addAction({
                id: "Execute Query",
                label: "Execute Query",
                keybindings: [monaco.KeyCode.F8, monaco.KeyMod.CtrlCmd | monaco.KeyCode.Enter],
                contextMenuGroupId: "navigation",
                contextMenuOrder: 1.5,
                run: () => js_db_execute()
            });

            editor.addAction({
                id: "Describe Table",
                label: "Describe Table",
                keybindings: [],
                contextMenuGroupId: "navigation",
                contextMenuOrder: 1.5,
                run: () => js_db_describe()
            });

            editor.addAction({
                id: "Execute/Test Procedure",
                label: "Execute/Test Procedure",
                keybindings: [],
                contextMenuGroupId: "navigation",
                contextMenuOrder: 1.5,
                run: () => js_db_execute_proc()
            });


            editor.addAction({
                id: "Explain Query",
                label: "Explain Query",
                keybindings: [monaco.KeyCode.F5],
                contextMenuGroupId: "navigation",
                contextMenuOrder: 1.5,
                run: () => js_db_explain()
            });
         
            resolve(editor);
        });
    });
}



function js_window_spliter() {
    const vsplit = document.getElementById("vsplit");
    const sidebar = document.querySelector(".sidebar");

    vsplit.addEventListener("mousedown", () => {
        document.onmousemove = evt => {
            sidebar.style.width = evt.clientX + "px";
        };
        document.onmouseup = () => (document.onmousemove = null);
    });

    const hsplit = document.getElementById("hsplit");
    const editorContainer = document.getElementById("editor-container");

    hsplit.addEventListener("mousedown", e => {
        const startY = e.clientY;
        const startHeight = editorContainer.offsetHeight;

        document.onmousemove = evt => {
            editorContainer.style.flex = "0 0 auto";
            editorContainer.style.height = (startHeight + (evt.clientY - startY)) + "px";
            if (appState.editorSQL) appState.editorSQL.layout(); // Atualiza Monaco
        };
        document.onmouseup = () => (document.onmousemove = null);
    });
}


async function js_window_autostart() {
    var sql_autostart = null;

    if (window.location.href.indexOf("?template") >= 0) {
        sql_autostart = window.opener.appState.tmp_template_code;
        id_menu_template_name.innerText = window.opener.appState.tmp_template_name;
        id_tree_obj.innerHTML = window.opener.id_tree_obj.innerHTML;
    }

    if (window.location.href.indexOf("?openfile") >= 0) {
        sql_autostart = window.opener.appState.tmp_datafile;
    }

    appState = {
        object_tables: [],
        object_users: [],
        object_dbtree: "",
        session_id: Date.now().toString(),
        tm_elapsed: new TTimer(
            function () {
                id_menu_stop.disabled = false;
                id_menu_execute.disabled = true;
            },
            function () {
                id_menu_stop.disabled = true;
                id_menu_execute.disabled = false;
            },
            function (e) {
                id_menu_timer.innerHTML = e;
            }
        ),
        grid_query: new TGrid("id_grid_dados", {
            "fetch": true, "export": true, "edit": true, "sorter": true,
            "on_cell_view": showCellValue,
            "on_button_fetch": js_db_fetch,
            "on_export_data": js_export_to_file,
            "on_row_dbl_click": js_db_grid_editrow
        }),

        grid_find_objects: new TGrid("id_find_object_grid", { "on_cell_view": showCellValue, "on_row_dbl_click": js_db_grid_editrow }),
        grid_view_sessions: new TGrid("id_view_sessions_grid", { "on_cell_view": showCellValue, "on_row_dbl_click": js_db_grid_editrow }),
        grid_recall_sql: new TGrid("id_recall_sql_grid", { "on_cell_view": showCellValue, "on_row_dbl_click": js_db_grid_editrow }),
        grid_workdata_import: new TGrid("id_workdata_import_grid", { "on_cell_view": showCellValue, "on_row_dbl_click": js_db_grid_editrow }),
        grid_preferences_myfiles: new TGrid("id_preferences_myfiles", { "on_cell_view": showCellValue, "on_row_dbl_click": js_db_grid_editrow }),

        tree_login: new TreeView('log'),
        tree_objects: new TreeView('obj'),
        tree_templates: new TreeView('tem'),
        config_loaded: false,
        editorSQL: await js_window_create_editor_sql(sql_autostart),
        last_output: ""
    };


    appState.tree_objects.endNodeClick = "js_ddl_view";
    appState.tree_login.endNodeClick = "js_tree_login_saved";
    appState.tree_login.endNodeText = "nodeValue.split('/')[0] + '@' + nodeValue.split('/')[2]";
    appState.tree_templates.endNodeClick = "js_templates_open_item";
    appState.tree_templates.endNodeText = "nodeValue.split('|').at(-1)";

    js_window_spliter();
    js_preferences_load();


    window.addEventListener("beforeunload", function (e) {
        localStorage.setItem('F5-CONTENT', appState.editorSQL.getValue());
        localStorage.setItem('F5-TEMPLATE', id_menu_template_name.innerText);
        js_connection_logoff();
        e.preventDefault();
        e.returnValue = "";
    });

    document.addEventListener("click", (event) => {
        const popup = document.getElementById("id_popup_preferences");

        if (!popup.contains(event.target)) {
            popup.style.display = "none";
        }
    });    



    document.body.style.display = "block";

    if (window.location.href.indexOf("?tab") >= 0) {
        id_login_database.innerHTML = window.opener.id_login_database.innerHTML;
        id_login_direct.innerHTML = window.opener.id_login_direct.innerHTML;
        id_login_username.value = window.opener.id_login_username.value;
        id_login_password.value = window.opener.id_login_password.value;
        id_login_database.value = window.opener.id_login_database.value;
        id_login_direct.value = window.opener.id_login_direct.value;
        js_connection_login();
    }


    document.addEventListener("keydown", function (e) {
        const popup = document.querySelector("#id_popup_preferences");
        if (!popup) return;
        const shortcuts = popup.querySelectorAll(".popup-item .shortcut");
        shortcuts.forEach(shortcut => {
            const keys = shortcut.textContent
                .toLowerCase()
                .replace(/\s/g, "")
                .split("+");

            const key = keys.find(k =>
                !["ctrl", "shift", "alt", "meta"].includes(k)
            );
            const match =
                e.ctrlKey  === keys.includes("ctrl") &&
                e.shiftKey === keys.includes("shift") &&
                e.altKey   === keys.includes("alt") &&
                e.metaKey  === keys.includes("meta") &&
                (
                    e.key.toLowerCase() === key ||
                    e.code.toLowerCase() === "key" + key
                );
            if (!match) return;
            e.preventDefault();
            e.stopPropagation();
            const item = shortcut.closest(".popup-item");
            item.click();
        });
    }, true);

    
    history.pushState(null, '', '/');

    var f5_data = localStorage.getItem('F5-CONTENT');
    var f5_template = localStorage.getItem('F5-TEMPLATE');

    if (sql_autostart == null && f5_data != null) {
        appState.editorSQL.setValue(f5_data);
        localStorage.removeItem('F5-CONTENT');
    }

    if (sql_autostart == null && f5_template != null) {
        id_menu_template_name.innerText = f5_template;
        localStorage.removeItem('F5-TEMPLATE');
    }
}



function js_window_popup(name, content, tp = 'HTML') {
    page = `<html>
            <head>
                <script src="/js/funcs.js"></script>
                <TITLE>${name}</title>
                <style>
                html,
                body {
                    margin: 0;
                    padding: 0;
                    height: 100%;
                    background: #f7f7f8;
                    color: #1f1f1f;
                    font-family: 'Courier New', Courier, monospace;
                    font-size: 12px;
                    padding: 10px;
                    <scroll>
                }

                table {
                    border-collapse: collapse;
                    font-size: 12px;
                    margin-bottom: 20px;
                }
                th, td {
                    border: 1px solid black;
                    padding: 4px 8px;
                    text-align: left;
                }
                th {
                    background-color: #f0f0f0;
                }
                textarea {
                    width: 100%;
                    height: calc(100% - 100px);
                    box-sizing: border-box;
                    resize: none;
                }                    
          </style>    
        </head>
        <body>
           <H2><title></H2>
           <hr>
           <pre><xxxx></pre>
        </body>
        </html>
    `;
    new_name = name;
    if ( new_name.startsWith("[") ) {
        new_name = new_name + " " + Date.now();
    }
    if (tp.toUpperCase() == "HTML") {
        x = window.open('', new_name);
        x.document.write(page.replaceAll('<xxxx>', content).replaceAll('<title>', name).replaceAll("<scroll>", ""));
        return x;
    }

    if (tp.toUpperCase() == "CODE") {
        x = window.open('', new_name);
        x.document.write(page
            .replaceAll('<xxxx>', "<textarea spellcheck=\"false\" readonly>" + content + "</textarea>")
            .replaceAll('<title>', name)
            .replaceAll("<scroll>", "overflow: hidden;")
        );
        return x;
    }


    if (tp.toUpperCase() == "BLOB") {
        blob = new Blob([content], { type: tp });
        tp = detectMimeType(content);
        bytes = Uint8Array.from(atob(content), c => c.charCodeAt(0));
        blob = new Blob([bytes], { type: tp });
        x = window.open(URL.createObjectURL(blob), new_name);
        return x
    }

    return x;
}



function js_window_fileopen() {
    const fileInput = document.getElementById('fileInput');
    fileInput.value = '';
    fileInput.click();

    fileInput.onchange = (event) => {
        const file = event.target.files[0];
        if (!file) {
            return;
        }

        const reader = new FileReader();
        reader.onload = (e) => {
            const content = e.target.result;
            appState.tmp_datafile = content;
            window.open("/?openfile")
        };
        reader.readAsText(file);
    };
}


function js_window_last_sql() {
    js_window_popup('LAST_SQL', last_sql_executed);
}
