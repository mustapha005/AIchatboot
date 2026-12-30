package ma.crediz.app.catalog;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Métadonnées (produits + catalogue des champs) exposées à l'interface
 * pour les libellés, groupes et limites. Accessible à tout utilisateur authentifié.
 */
@RestController
@RequestMapping("/api/meta")
public class MetaController {

    @GetMapping
    public Map<String, Object> meta() {
        List<Map<String, Object>> products = new ArrayList<>();
        for (ProductType product : ProductType.values()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", product.name());
            item.put("label", product.getLabel());
            item.put("maxAmount", product.getMaxAmount());
            item.put("minDuration", product.getMinDuration());
            item.put("maxDuration", product.getMaxDuration());
            products.add(item);
        }
        List<Map<String, Object>> fields = new ArrayList<>();
        for (FieldSpec spec : FieldCatalog.FIELDS) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", spec.key());
            item.put("label", spec.label());
            item.put("group", spec.group());
            item.put("type", spec.type().name());
            item.put("example", spec.example());
            fields.add(item);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("products", products);
        out.put("fields", fields);
        return out;
    }
}
