package com.giufaz.magnolia.localepublishing.jcr;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;

import javax.jcr.Binary;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.PropertyType;
import javax.jcr.RepositoryException;
import javax.jcr.Value;

/** Fingerprints of JCR content: equal fingerprints mean equal content; volatile metadata does not count. */
final class Fingerprints {

    private Fingerprints() {
    }

    /** Type and values in clear; a binary by its SHA-256. Values are length-prefixed, so no two lists give the same text. */
    static String of(Property property) throws RepositoryException {
        StringBuilder text = new StringBuilder(PropertyType.nameFromValue(property.getType()));
        if (property.isMultiple()) {
            text.append('[');
            for (Value value : property.getValues()) {
                append(text, value);
            }
            text.append(']');
        } else {
            append(text, property.getValue());
        }
        return text.toString();
    }

    /** A whole node with everything inside it that is published with it, as a SHA-256. */
    static String ofWholeNode(Node node) throws RepositoryException {
        return sha256(deepText(node));
    }

    // properties by name, children in their order
    private static String deepText(Node node) throws RepositoryException {
        StringBuilder text = new StringBuilder("{").append(JcrNodes.primaryType(node)).append('|');
        Map<String, String> properties = new TreeMap<>();
        for (PropertyIterator it = node.getProperties(); it.hasNext();) {
            Property property = it.nextProperty();
            if (PropertyKinds.counts(property.getName())) {
                properties.put(property.getName(), of(property));
            }
        }
        properties.forEach((name, value) -> text.append(name).append('=').append(value).append(';'));
        text.append('|');
        for (NodeIterator it = node.getNodes(); it.hasNext();) {
            Node child = it.nextNode();
            if (PublicationScope.includes(child)) {
                text.append(child.getName()).append(deepText(child));
            }
        }
        return text.append('}').toString();
    }

    private static void append(StringBuilder text, Value value) throws RepositoryException {
        String clear = value.getType() == PropertyType.BINARY ? "sha256:" + sha256(value.getBinary()) : value.getString();
        text.append(':').append(clear.length()).append(':').append(clear);
    }

    private static String sha256(Binary binary) throws RepositoryException {
        try (InputStream in = binary.getStream()) {
            MessageDigest digest = sha256();
            byte[] buffer = new byte[8192];
            for (int n; (n = in.read(buffer)) > 0;) {
                digest.update(buffer, 0, n);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (IOException e) {
            throw new RepositoryException("Cannot read a binary value", e);
        } finally {
            binary.dispose();
        }
    }

    private static String sha256(String text) {
        return HexFormat.of().formatHex(sha256().digest(text.getBytes(StandardCharsets.UTF_8)));
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
