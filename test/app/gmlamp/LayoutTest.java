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
                "tile", "ring", "lamp_blue", "lamp_green", "lamp_red", "lamp_grey", "g_layer"}) {
            check(name + " is " + TILE_DP + "dp square",
                    intrinsicDp(parse("res/drawable/" + name + ".xml")) == TILE_DP);
        }

        Element lamp = byId(images, "@+id/lamp");
        check("a new widget starts grey",
                lamp != null && "@drawable/lamp_grey".equals(attr(lamp, "src")));
        Element ring = byId(images, "@+id/ring");
        check("a new widget starts with no ring",
                ring != null && "gone".equals(attr(ring, "visibility")));

        palette();
        ringInsideCircle();
        settingsScreen();
        urlDialog();

        System.out.println(checks + " checks, " + failures + " failed");
        if (failures > 0) {
            System.exit(1);
        }
    }

    private static void palette() throws Exception {
        expectColor("lamp_blue", "solid", "#2c63e6");
        expectColor("lamp_green", "solid", "#2fbf5a");
        expectColor("lamp_red", "solid", "#d94040");
        expectColor("lamp_grey", "solid", "#7a828c");
        expectColor("ring", "stroke", "#f08a24");
        Element path = (Element) parse("res/drawable/g.xml").getElementsByTagName("path").item(0);
        String fill = path == null ? null : attr(path, "fillColor");
        check("g path fill is #F6F3F2 (got " + fill + ")", "#F6F3F2".equalsIgnoreCase(fill));
    }

    // A notification style that crops the badge to a circle must cut only the tile's corners.
    // The ring's stroke lies inside its oval, so the oval is its outer edge.
    private static void ringInsideCircle() throws Exception {
        Element ring = parse("res/drawable/ring.xml");
        Element oval = firstChildElement(ring);
        int inset = dp(attr(ring, "inset"));
        int outer = intrinsicDp(oval);
        check("ring is an oval", "oval".equals(attr(oval, "shape")));
        check("ring is centred and fits the tile's inscribed circle",
                outer > 0 && outer + 2 * inset == TILE_DP && outer <= TILE_DP);
    }

    // The settings screen is a plain preference list: tappable rows in a fixed order.
    private static void settingsScreen() throws Exception {
        Element root = parse("res/layout/settings.xml");
        check("settings scrolls", "ScrollView".equals(root.getTagName()));
        for (String tag : new String[] {"Spinner", "Button", "EditText"}) {
            check("settings has no " + tag, root.getElementsByTagName(tag).getLength() == 0);
        }

        String[] order = {"url_row", "notify_idle", "idle_grace_row", "notify_unreachable",
                "unreachable_grace_row", "notify_action", "system_settings"};
        NodeList all = root.getElementsByTagName("*");
        int next = 0;
        for (int i = 0; i < all.getLength() && next < order.length; i++) {
            Element element = (Element) all.item(i);
            String name = order[next];
            if (!("@+id/" + name).equals(attr(element, "id"))) {
                continue;
            }
            next++;
            check(name + " is at least 56dp high", "56dp".equals(attr(element, "minHeight")));
            check(name + " has 16dp side padding", "16dp".equals(attr(element, "paddingStart"))
                    && "16dp".equals(attr(element, "paddingEnd")));
            check(name + " shows touch feedback", "?android:attr/selectableItemBackground"
                    .equals(attr(element, "background")));
            check(name + " grows with its text",
                    "wrap_content".equals(attr(element, "layout_height")));
            if ("Switch".equals(element.getTagName())) {
                check(name + " shows the stored setting after recreation",
                        "false".equals(attr(element, "saveEnabled")));
            } else {
                check(name + " is tappable", "true".equals(attr(element, "clickable"))
                        && "true".equals(attr(element, "focusable")));
            }
        }
        check("settings rows are in order", next == order.length);

        Element dimens = parse("res/values/dimens.xml");
        Element maxWidth = (Element) dimens.getElementsByTagName("dimen").item(0);
        check("settings content is at most 600dp wide", maxWidth != null
                && "settings_max_width".equals(maxWidth.getAttribute("name"))
                && "600dp".equals(maxWidth.getTextContent().trim()));
    }

    private static void urlDialog() throws Exception {
        Element field = (Element) parse("res/layout/url_dialog.xml")
                .getElementsByTagName("EditText").item(0);
        check("url dialog has a field", field != null);
        if (field != null) {
            check("url field is a single-line URI", "textUri".equals(attr(field, "inputType"))
                    && "true".equals(attr(field, "singleLine")));
        }
    }

    private static void expectColor(String drawable, String tag, String color) throws Exception {
        Element element = (Element) parse("res/drawable/" + drawable + ".xml")
                .getElementsByTagName(tag).item(0);
        String actual = element == null ? null : attr(element, "color");
        check(drawable + " " + tag + " is " + color + " (got " + actual + ")",
                color.equalsIgnoreCase(actual));
    }

    private static Element byId(NodeList elements, String id) {
        for (int i = 0; i < elements.getLength(); i++) {
            Element element = (Element) elements.item(i);
            if (id.equals(attr(element, "id"))) {
                return element;
            }
        }
        return null;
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
