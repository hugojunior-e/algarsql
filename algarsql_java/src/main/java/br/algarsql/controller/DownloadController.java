package br.algarsql.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
    public String listarArquivosDownload( HttpServletResponse response,HttpServletRequest request,HttpSession session ) throws IOException {

        String tempDir = Paths.get(Constants.WORKDIR, "workspace", "temp").toString();
        Path pasta = Paths.get( tempDir );

        Object o = session.getAttribute("username");
        String u = o.toString();        

        StringBuilder html = new StringBuilder();

        try (Stream<Path> arquivos = Files.list(pasta)) {
            arquivos
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().startsWith( u.toLowerCase() + "-"))
                    .sorted()
                    .forEach(p -> {
                        String nome = p.getFileName().toString();
                        html.append( String.format("""
                            <tr>
                                <td>
                                  <a style="cursor: pointer;"  onclick="js_download('%s')"> %s </a>
                                </td>
                                <td>
                                    %.2f MB
                                </td>
                            </tr>
                        """, nome, nome, p.toFile().length() / 1024.0 / 1024.0));
                    });
        }

        return "<table>" + html.toString() + "</table>";
    }

}
