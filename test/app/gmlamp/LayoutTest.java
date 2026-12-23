package app.gmlamp;

import java.io.File;

import javax.xml.parsers.DocumentBuilderFactory;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Checks the widget layout scales every layer by the same factor: each layer fills the cell with
 * fitCenter, and each layer drawable has the tile's square size. Run with {@code ./test.sh}.
 */
public final class LayoutTest {
    private static final String ANDROID = "http://schemas.android.com/apk/res/android";
    private static final int TILE_DP = 56;

    private static int checks = 0;
    private static int failures = 0;

    public static void main(String[] args) throws Exception {
        Element root = parse("res/layout/widget.xml");
        check("root fills the cell", "match_parent".equals(attr(root, "layout_width"))
                && "match_parent".equals(attr(root, "layout_height")));
        check("root leaves a 4dp border", "4dp".equals(attr(root, "padding")));

        NodeList images = root.getElementsByTagName("ImageView");
        check("four layers", images.getLength() == 4);
        for (int i = 0; i < images.getLength(); i++) {
            Element image = (Element) images.item(i);
            String src = attr(image, "src");
            check(src + " fills the cell", "match_parent".equals(attr(image, "layout_width"))
                    && "match_parent".equals(attr(image, "layout_height")));
            check(src + " is fitCenter", "fitCenter".equals(attr(image, "scaleType")));
        }

        for (String name : new String[] {
                "tile", "ring", "lamp_green", "lamp_red", "lamp_grey", "g_layer"}) {
            check(name + " is " + TILE_DP + "dp square",
                    intrinsicDp(parse("res/drawable/" + name + ".xml")) == TILE_DP);
        }

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    /** Intrinsic side of a square shape, vector, or inset drawable, or -1 if not square. */
    private static int intrinsicDp(Element drawable) throws Exception {
        switch (drawable.getTagName()) {
            case "shape": {
                Element size = (Element) drawable.getElementsByTagName("size").item(0);
                return square(attr(size, "width"), attr(size, "height"));
            }
            case "vector":
                return square(attr(drawable, "width"), attr(drawable, "height"));
            case "inset": {
                String ref = attr(drawable, "drawable");
                Element inner = ref.isEmpty()
                        ? firstChildElement(drawable)
                        : parse("res/drawable/" + ref.replace("@drawable/", "") + ".xml");
                int side = intrinsicDp(inner);
                return side < 0 ? -1 : side + 2 * dp(attr(drawable, "inset"));
            }
            default:
                return -1;
        }
    }

    private static int square(String width, String height) {
        return width.equals(height) ? dp(width) : -1;
    }

    private static int dp(String value) {
        return Integer.parseInt(value.replace("dp", ""));
    }

    private static Element firstChildElement(Element parent) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            if (children.item(i) instanceof Element) {
                return (Element) children.item(i);
            }
        }
        throw new IllegalArgumentException("no child drawable in <" + parent.getTagName() + ">");
    }

    private static String attr(Element element, String name) {
        return element.getAttributeNS(ANDROID, name);
    }

    private static Element parse(String path) throws Exception {
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        return factory.newDocumentBuilder().parse(new File(path)).getDocumentElement();
    }

    private static void check(String name, boolean ok) {
        checks++;
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name);
        }
    }
}
