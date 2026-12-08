package bingo.servidor;

import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.helpers.DefaultHandler;

final class RegistroJugadores {
    private static final String DTD = "jugadores.dtd";
    private final Path archivo;
    private final Map<String, Sala.Saldo> saldos = new ConcurrentHashMap<>();
    private Map<String, Integer> guardados = Map.of();

    RegistroJugadores(Path archivo) throws IOException {
        this.archivo = archivo.toAbsolutePath().normalize();
        if (!Files.notExists(this.archivo)) {
            guardados = leer();
            guardados.forEach((alias, creditos) -> saldos.put(alias, new Sala.Saldo(creditos)));
        }
    }

    Sala.Saldo obtenerSaldo(String alias) {
        return saldos.computeIfAbsent(alias, clave -> new Sala.Saldo());
    }

    static boolean aliasValido(String alias) {
        return !alias.isEmpty() && alias.codePoints().noneMatch(c -> Character.isWhitespace(c)
                || c < 0x20 || (c >= 0xD800 && c <= 0xDFFF) || c == 0xFFFE || c == 0xFFFF);
    }

    synchronized void guardarCambios() throws IOException {
        Map<String, Integer> copia = new TreeMap<>();
        saldos.forEach((alias, saldo) -> copia.put(alias, saldo.creditos()));
        if (!copia.equals(guardados)) {
            escribir(copia);
            guardados = copia;
        }
    }

    private Map<String, Integer> leer() throws IOException {
        try {
            DocumentBuilderFactory fabrica = DocumentBuilderFactory.newInstance();
            fabrica.setValidating(true);
            fabrica.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            fabrica.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            fabrica.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");

            DocumentBuilder lector = fabrica.newDocumentBuilder();
            Path dtd = archivo.resolveSibling(DTD);
            lector.setEntityResolver((publicId, systemId) -> {
                if (dtd.toUri().equals(URI.create(systemId))) {
                    return new InputSource(Files.newInputStream(dtd));
                }
                throw new SAXException("Solo se permite " + DTD);
            });
            lector.setErrorHandler(new DefaultHandler() {
                @Override
                public void error(SAXParseException e) throws SAXException {
                    throw e;
                }
            });

            Document documento = lector.parse(archivo.toFile());
            if (!documento.getDocumentElement().getTagName().equals("jugadores")
                    || documento.getDoctype() == null || !DTD.equals(documento.getDoctype().getSystemId())) {
                throw new IOException("Formato incorrecto en " + archivo.getFileName());
            }

            Map<String, Integer> resultado = new TreeMap<>();
            NodeList jugadores = documento.getDocumentElement().getElementsByTagName("jugador");
            for (int i = 0; i < jugadores.getLength(); i++) {
                Element jugador = (Element) jugadores.item(i);
                String alias = jugador.getAttribute("alias");
                int saldo = Integer.parseInt(jugador.getAttribute("saldo"));
                if (!aliasValido(alias) || saldo < 0 || resultado.putIfAbsent(alias, saldo) != null) {
                    throw new IOException("Alias o saldo incorrecto en " + archivo.getFileName());
                }
            }
            return resultado;
        } catch (ParserConfigurationException | SAXException | IllegalArgumentException e) {
            throw new IOException("No se pudo leer " + archivo.getFileName() + ": " + e.getMessage(), e);
        }
    }

    private void escribir(Map<String, Integer> jugadores) throws IOException {
        Path temporal = archivo.resolveSibling(archivo.getFileName() + ".tmp");
        try {
            Document documento = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument();
            Element raiz = documento.createElement("jugadores");
            documento.appendChild(raiz);
            jugadores.forEach((alias, saldo) -> {
                Element jugador = documento.createElement("jugador");
                jugador.setAttribute("alias", alias);
                jugador.setAttribute("saldo", saldo.toString());
                raiz.appendChild(jugador);
            });

            Transformer transformador = TransformerFactory.newInstance().newTransformer();
            transformador.setOutputProperty(OutputKeys.DOCTYPE_SYSTEM, DTD);
            transformador.setOutputProperty(OutputKeys.INDENT, "yes");
            try (OutputStream salida = Files.newOutputStream(temporal)) {
                transformador.transform(new DOMSource(documento), new StreamResult(salida));
            }
            Files.move(temporal, archivo, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (ParserConfigurationException | TransformerException e) {
            throw new IOException("No se pudo escribir " + archivo.getFileName(), e);
        } finally {
            Files.deleteIfExists(temporal);
        }
    }
    
}
