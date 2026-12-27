package com.chatqna.service;

import com.chatqna.config.AppProperties;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

@Service
public class DocumentParserService {

    public record TextChunk(int index, String text) {}

    private final AppProperties appProperties;

    public DocumentParserService(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public String extractText(MultipartFile file) {
        String originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.txt";
        String lowerName = originalName.toLowerCase(Locale.ROOT);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("Could not read uploaded file: " + e.getMessage());
        }

        if (bytes.length == 0) {
            throw new IllegalArgumentException("Uploaded file is empty");
        }

        String text;
        if (lowerName.endsWith(".pdf")) {
            text = extractPdf(bytes);
        } else if (lowerName.endsWith(".docx")) {
            text = extractDocx(bytes);
        } else if (lowerName.endsWith(".html") || lowerName.endsWith(".htm")) {
            String raw = new String(bytes, StandardCharsets.UTF_8);
            text = stripHtml(raw);
        } else if (lowerName.endsWith(".txt") || lowerName.endsWith(".md")
                || lowerName.endsWith(".csv") || lowerName.endsWith(".json")
                || lowerName.endsWith(".log")
                || (file.getContentType() != null && file.getContentType().startsWith("text/"))) {
            text = new String(bytes, StandardCharsets.UTF_8);
        } else {
            throw new IllegalArgumentException("Unsupported file format. Please upload PDF, DOCX, TXT, MD, CSV, JSON, or HTML.");
        }

        String normalized = normalizeWhitespace(text);
        if (normalized.isBlank()) {
            throw new IllegalArgumentException("No readable text could be extracted from " + originalName);
        }
        return normalized;
    }

    public List<TextChunk> chunkText(String fullText) {
        int chunkSize = Math.max(200, appProperties.getRag().getChunkSize());
        int overlap = Math.max(0, Math.min(appProperties.getRag().getChunkOverlap(), chunkSize / 2));

        List<TextChunk> chunks = new ArrayList<>();
        int length = fullText.length();
        int start = 0;
        int index = 0;

        while (start < length) {
            int targetEnd = Math.min(start + chunkSize, length);
            int end = targetEnd;

            if (targetEnd < length) {
                int searchFrom = Math.max(start + chunkSize / 2, start + 1);
                int lastNewline = fullText.lastIndexOf('\n', targetEnd);
                int lastPeriod = fullText.lastIndexOf(". ", targetEnd);
                int lastSpace = fullText.lastIndexOf(' ', targetEnd);

                if (lastNewline >= searchFrom) {
                    end = lastNewline + 1;
                } else if (lastPeriod >= searchFrom) {
                    end = lastPeriod + 2;
                } else if (lastSpace >= searchFrom) {
                    end = lastSpace + 1;
                }
            }

            String slice = fullText.substring(start, end).trim();
            if (!slice.isEmpty()) {
                chunks.add(new TextChunk(index++, slice));
            }

            if (end >= length) {
                break;
            }
            int nextStart = Math.max(end - overlap, start + 1);
            start = nextStart;
        }

        return chunks;
    }

    private String extractPdf(byte[] bytes) {
        try (PDDocument pdf = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(pdf);
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to parse PDF file: " + e.getMessage());
        }
    }

    private String extractDocx(byte[] bytes) {
        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if ("word/document.xml".equals(entry.getName())) {
                    byte[] xmlBytes = zis.readAllBytes();
                    DocumentBuilderFactory dbf = DocumentBuilderFactory.newInstance();
                    dbf.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                    dbf.setNamespaceAware(true);
                    Document doc = dbf.newDocumentBuilder().parse(new ByteArrayInputStream(xmlBytes));
                    NodeList paragraphs = doc.getElementsByTagNameNS("*", "p");
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < paragraphs.getLength(); i++) {
                        String pText = paragraphs.item(i).getTextContent();
                        if (pText != null && !pText.isBlank()) {
                            sb.append(pText.trim()).append("\n");
                        }
                    }
                    return sb.toString();
                }
            }
            throw new IllegalArgumentException("Invalid DOCX archive: word/document.xml missing");
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("Unable to parse DOCX file: " + e.getMessage());
        }
    }

    private String stripHtml(String html) {
        String withoutScripts = html.replaceAll("(?is)<(script|style).*?>.*?</\\1>", " ");
        return withoutScripts.replaceAll("(?is)<[^>]+>", " ");
    }

    private String normalizeWhitespace(String input) {
        return input
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replaceAll("[ \\t\\x0B\\f]+", " ")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }
}
