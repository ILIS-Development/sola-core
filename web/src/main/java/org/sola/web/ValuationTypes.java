package org.sola.web;

import jakarta.faces.model.SelectItem;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.sola.services.ejb.administrative.repository.entities.ValuationType;

/** The types of valuation, to show and to choose from. Read only by the pages that need them, as Registry databases have no such list. */
public class ValuationTypes implements Serializable {

    private final Map<String, String> names = new LinkedHashMap<>();
    private final Map<String, String> active = new LinkedHashMap<>();

    ValuationTypes(List<ValuationType> types) {
        for (ValuationType type : types) {
            names.put(type.getCode(), type.getDisplayValue());
            if ("c".equals(type.getStatus())) {
                active.put(type.getCode(), type.getDisplayValue());
            }
        }
    }

    public String name(String code) {
        return code == null ? "" : names.getOrDefault(code, code);
    }

    /** Those in use, and the one chosen before even if it was switched off since. */
    List<SelectItem> choices(String now) {
        return names.entrySet().stream().filter(type -> active.containsKey(type.getKey()) || type.getKey().equals(now))
                .map(type -> new SelectItem(type.getKey(), type.getValue())).toList();
    }
}
