package io.github.chrislee0.sheetweave;

import java.io.*;
import java.nio.charset.StandardCharsets;
import javax.xml.XMLConstants;
import javax.xml.parsers.*;
import org.w3c.dom.*;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;
import javax.xml.validation.*;
import javax.xml.transform.stream.StreamSource;

/** Shared schema, hardened XML parser and classpath resource loading. */
final class TemplateXml {
    private TemplateXml() {}

    static Schema grammar(String ui) {
        return ui==null ? Grammar.SCHEMA : Grammar.load(ui);
    }

    private static final class Grammar {
        static final Schema SCHEMA = load(null);
        private static Schema load(String ui) {
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            try (InputStream in = SheetWeave.class.getResourceAsStream("/sheetweave.xsd")) {
                if (in == null) throw new IllegalStateException("Missing sheetweave.xsd on classpath");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                StreamSource core = new StreamSource(in);
                return ui == null ? factory.newSchema(core) : factory.newSchema(new StreamSource[]{
                    core, new StreamSource(new StringReader(ui))});
            } catch (IOException | SAXException e) {
                throw new IllegalStateException("Cannot load bundled sheetweave.xsd", e);
            }
        }
    }

    static Element parse(String template, Schema schema) {
        if (template == null) throw new SheetWeaveException("A template is required");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setSchema(schema);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setErrorHandler(new DefaultHandler() {
                @Override public void error(SAXParseException e) throws SAXException { throw e; }
                @Override public void fatalError(SAXParseException e) throws SAXException { throw e; }
            });
            return builder.parse(new InputSource(new StringReader(template))).getDocumentElement();
        } catch (SAXParseException e) {
            throw new SheetWeaveException("Invalid XML template at line " + e.getLineNumber()
                + ", column " + e.getColumnNumber() + ": " + e.getMessage(), e);
        } catch (Exception ex) { throw new SheetWeaveException("Invalid XML template: " + ex.getMessage(), ex); }
    }

    static String resource(String name) throws IOException {
        String path = name.startsWith("/") ? name.substring(1) : name;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = SheetWeave.class.getClassLoader();
        try (InputStream input = loader.getResourceAsStream(path)) {
            if (input == null) throw new FileNotFoundException("Classpath resource: " + name);
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192]; int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            return output.toString(StandardCharsets.UTF_8.name());
        }
    }
}
