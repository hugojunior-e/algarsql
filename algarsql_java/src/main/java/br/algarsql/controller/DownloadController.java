package br.algarsql.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import br.algarsql.utils.Constants;
import br.algarsql.utils.Utils;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

@RestController
public class DownloadController {

    // ==========================================================================================
    //
    // ==========================================================================================

    @RequestMapping(value = "/download", method = { RequestMethod.GET, RequestMethod.POST })
    public ResponseEntity<InputStreamResource> download(HttpServletRequest request)
            throws Exception {
        String filename = request.getParameter("filename");
        String filePath = Utils.generateFileName(filename, true);
        File file = new File(filePath);
        InputStreamResource resource = new InputStreamResource(new FileInputStream(file));
        String encodedName = URLEncoder.encode(file.getName(), StandardCharsets.UTF_8);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(file.length()).header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + encodedName + "\"")
                .body(resource);
    }

    @RequestMapping(value = "/listarArquivosDownload", method = { RequestMethod.GET, RequestMethod.POST })
    public Map<String, Object> listarArquivosDownload2(HttpSession session) throws IOException {

        String tempDir = Paths.get(Constants.WORKDIR, "workspace", "temp").toString();
        Path pasta = Paths.get(tempDir);

        Object o = session.getAttribute("username");
        String u = o.toString();

        List<Map<String, Object>> arquivosDownload = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
        try (Stream<Path> arquivos = Files.list(pasta)) {
            for (Path p : arquivos
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith(u.toLowerCase() + "-"))
                    .sorted()
                    .toList()) {
                Map<String, Object> arquivo = new LinkedHashMap<>();
                arquivo.put("NAME", p.getFileName().toString());
                arquivo.put("SIZE", Files.size(p));
                arquivo.put("DATE", Files.getLastModifiedTime(p).toInstant()
                        .atZone(ZoneId.systemDefault()).format(formatter));
                arquivosDownload.add(arquivo);
            }
        }
        Map<String, Object> ret = new HashMap<>();
        ret.put("data", arquivosDownload);
        return ret;
    }

}
