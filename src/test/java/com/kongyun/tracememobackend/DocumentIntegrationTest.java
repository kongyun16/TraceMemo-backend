package com.kongyun.tracememobackend;

import static org.junit.jupiter.api.Assertions.*;

import com.kongyun.tracememobackend.exception.BusinessException;
import com.kongyun.tracememobackend.model.enums.DocumentStatusEnum;
import com.kongyun.tracememobackend.model.req.project.ProjectCreateRequest;
import com.kongyun.tracememobackend.service.*;

import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.transaction.annotation.Transactional;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.zip.*;

@SpringBootTest
@Transactional
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DocumentIntegrationTest {
    @Autowired DocumentService documentService;
    @Autowired ProjectService projectService;
    @Autowired UserService userService;
    @Autowired DocumentParser documentParser;
    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeAll
    void schema() throws Exception {
        try (var connection = jdbcTemplate.getDataSource().getConnection()) {
            ScriptUtils.executeSqlScript(connection, new FileSystemResource("sql/document.sql"));
            try (var columns =
                    connection
                            .getMetaData()
                            .getColumns(
                                    connection.getCatalog(),
                                    null,
                                    "source_document",
                                    "objectKey")) {
                if (!columns.next()) {
                    ScriptUtils.executeSqlScript(
                            connection, new FileSystemResource("sql/document_cos_migration.sql"));
                }
            }
        }
    }

    @Test
    void lifecycleAndPermissions() {
        String suffix = UUID.randomUUID().toString();
        Long managerId = userService.userRegister("doc-" + suffix, "password123", "password123");
        Long outsiderId = userService.userRegister("out-" + suffix, "password123", "password123");
        ProjectCreateRequest request = new ProjectCreateRequest();
        request.setProjectName("资料测试");
        Long projectId = projectService.create(request, managerId);
        Long id =
                documentService.importDocument(
                        projectId,
                        "纪要",
                        "txt",
                        ("第一段" + (char) 10 + "第二段").getBytes(StandardCharsets.UTF_8),
                        managerId);
        assertEquals(DocumentStatusEnum.READY, documentService.get(id, managerId).getStatus());
        assertNull(
                jdbcTemplate.queryForObject(
                        "SELECT content FROM source_document WHERE id=?", byte[].class, id));
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT objectKey FROM source_document WHERE id=?", String.class, id));
        assertEquals(2, documentService.paragraphs(id, managerId).size());
        assertEquals(2, documentService.paragraphs(id, managerId).get(1).getParagraphNumber());
        assertEquals(1, documentService.list(projectId, "纪", 1, 5, managerId).getTotalRow());
        assertThrows(BusinessException.class, () -> documentService.get(id, outsiderId));
        documentService.retry(id, managerId);
        assertEquals(2, documentService.paragraphs(id, managerId).size());
        Long failedId =
                documentService.importDocument(
                        projectId, "坏文件.docx", "docx", new byte[] {1}, managerId);
        assertEquals(
                DocumentStatusEnum.FAILED, documentService.get(failedId, managerId).getStatus());
        documentService.retry(failedId, managerId);
        assertEquals(
                DocumentStatusEnum.FAILED, documentService.get(failedId, managerId).getStatus());
        documentService.delete(failedId, managerId);
        assertThrows(BusinessException.class, () -> documentService.get(failedId, managerId));
        projectService.archive(projectId, managerId);
        assertThrows(BusinessException.class, () -> documentService.retry(id, managerId));
        assertThrows(BusinessException.class, () -> documentService.delete(id, managerId));
        assertEquals(2, documentService.paragraphs(id, managerId).size());
    }

    @Test
    void docxAndInvalidEncoding() throws Exception {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(
                    ("<w:document"
                         + " xmlns:w='http://schemas.openxmlformats.org/wordprocessingml/2006/main'><w:body><w:p><w:r><w:t>正文</w:t></w:r></w:p></w:body></w:document>")
                            .getBytes(StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        assertEquals("正文", documentParser.parse(bytes.toByteArray(), "docx").getFirst());
        assertThrows(Exception.class, () -> documentParser.parse(new byte[] {(byte) 255}, "txt"));
    }
}
