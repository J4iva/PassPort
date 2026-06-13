package com.passport.core.model;

import com.google.gson.JsonObject;
import com.passport.core.util.IsoUtc;
import com.passport.core.util.Uuids;

/**
 * Registro de asignatura → {@code data/subjects/<id>.json} (§5.1 del doc).
 * UNIQUE por nombre en PASS; crear-por-nombre es seguro (PASS deduplica).
 */
public record SubjectRecord(
        String id,
        String name,
        String color,
        boolean archived,
        String updatedAt) {

    /** Crea una asignatura nueva con UUID generado por el código y {@code updated_at} = ahora. */
    public static SubjectRecord create(String name) {
        return new SubjectRecord(Uuids.newId(), name.trim(), "", false, IsoUtc.now());
    }

    /** Serializa al JSON EXACTO que importa PASS. */
    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("name", name);
        o.addProperty("color", color == null ? "" : color);
        o.addProperty("archived", archived);
        o.addProperty("updated_at", updatedAt);
        return o;
    }
}
