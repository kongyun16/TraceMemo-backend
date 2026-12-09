package com.kongyun.tracememobackend.service;

import org.springframework.stereotype.Component;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;

/** 提取TXT及DOCX原文，过滤空段并限制正文规模。 */
@Component
public class DocumentParser {
    /** 按原文结构提取非空段落，解析失败由调用方保留资料并记录状态。 */
    public List<String> parse(byte[] content, String fileType) throws Exception {
        String text;
        if ("txt".equals(fileType)) {
            text =
                    StandardCharsets.UTF_8
                            .newDecoder()
                            .onMalformedInput(CodingErrorAction.REPORT)
                            .decode(ByteBuffer.wrap(content))
                            .toString();
        } else {
            byte[] xml = null;
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(content))) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if ("word/document.xml".equals(entry.getName())) {
                        xml = zip.readNBytes(10 * 1024 * 1024 + 1);
                        if (xml.length > 10 * 1024 * 1024) throw new IOException("解压后正文超过10MB");
                        break;
                    }
                }
            }
            if (xml == null) throw new IOException("DOCX缺少正文");
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            var document = factory.newDocumentBuilder().parse(new ByteArrayInputStream(xml));
            var paragraphs =
                    document.getElementsByTagNameNS(
                            "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "p");
            StringBuilder body = new StringBuilder();
            for (int index = 0; index < paragraphs.getLength(); index++)
                body.append(paragraphs.item(index).getTextContent()).append((char) 10);
            text = body.toString();
        }
        List<String> result = new ArrayList<>();
        for (String line : text.replace("﻿", "").split("\\R")) {
            String paragraph = line.strip();
            if (paragraph.isEmpty()) continue;
            if (paragraph.length() > 50000) throw new IOException("单段正文超过50000字符");
            result.add(paragraph);
            if (result.size() > 10000) throw new IOException("正文超过10000段");
        }
        if (result.isEmpty()) throw new IOException("未提取到正文，请检查文件内容");
        return result;
    }
}
