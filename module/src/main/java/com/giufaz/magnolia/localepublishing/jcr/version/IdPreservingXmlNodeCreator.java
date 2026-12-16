package com.giufaz.magnolia.localepublishing.jcr.version;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javax.jcr.Binary;
import javax.jcr.Property;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Value;

import org.xml.sax.ContentHandler;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.AttributesImpl;

/** Creates nodes by feeding JCR system view XML to an import handler: the only standard way to create a node with a given identifier. */
final class IdPreservingXmlNodeCreator {

    private static final String SV = "http://www.jcp.org/jcr/sv/1.0";

    private final ContentHandler handler;
    private final Session session;

    IdPreservingXmlNodeCreator(ContentHandler handler, Session session) {
        this.handler = handler;
        this.session = session;
    }

    void startDocument() throws SAXException, RepositoryException {
        handler.startDocument();
        handler.startPrefixMapping("sv", SV);
        for (String prefix : session.getNamespacePrefixes()) {
            if (!prefix.isEmpty() && !"sv".equals(prefix) && !"xml".equals(prefix)) {
                handler.startPrefixMapping(prefix, session.getNamespaceURI(prefix));
            }
        }
    }

    void endDocument() throws SAXException {
        handler.endDocument();
    }

    void startNode(String name) throws SAXException {
        AttributesImpl attributes = new AttributesImpl();
        attributes.addAttribute(SV, "name", "sv:name", "CDATA", name);
        handler.startElement(SV, "node", "sv:node", attributes);
    }

    void endNode() throws SAXException {
        handler.endElement(SV, "node", "sv:node");
    }

    void property(String name, int type, boolean multiple, List<String> values) throws SAXException {
        AttributesImpl attributes = new AttributesImpl();
        attributes.addAttribute(SV, "name", "sv:name", "CDATA", name);
        attributes.addAttribute(SV, "type", "sv:type", "CDATA", PropertyType.nameFromValue(type));
        if (multiple) {
            attributes.addAttribute(SV, "multiple", "sv:multiple", "CDATA", "true");
        }
        handler.startElement(SV, "property", "sv:property", attributes);
        for (String value : values) {
            handler.startElement(SV, "value", "sv:value", new AttributesImpl());
            char[] chars = value.toCharArray();
            handler.characters(chars, 0, chars.length);
            handler.endElement(SV, "value", "sv:value");
        }
        handler.endElement(SV, "property", "sv:property");
    }

    void property(Property property) throws SAXException, RepositoryException {
        List<String> values = new ArrayList<>();
        if (property.isMultiple()) {
            for (Value value : property.getValues()) {
                values.add(text(value));
            }
        } else {
            values.add(text(property.getValue()));
        }
        property(property.getName(), property.getType(), property.isMultiple(), values);
    }

    private static String text(Value value) throws RepositoryException {
        if (value.getType() != PropertyType.BINARY) {
            return value.getString();
        }
        Binary binary = value.getBinary();
        try (InputStream in = binary.getStream()) {
            return Base64.getEncoder().encodeToString(in.readAllBytes());
        } catch (IOException e) {
            throw new RepositoryException("Cannot read binary value", e);
        } finally {
            binary.dispose();
        }
    }
}
