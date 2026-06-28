package network.vonix.dragonguard.core.storage;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import network.vonix.dragonguard.core.events.DragonEvent;

import java.io.IOException;
import java.util.UUID;

/**
 * Encodes/decodes {@link DragonEvent} instances to/from the
 * {@code (event_kind, payload_json)} pair stored in {@code dragon_events}.
 * Payload JSON carries the subtype-specific fields only (entity_uuid and
 * epoch_ms live in their own columns).
 */
final class EventCodec {

    private final ObjectMapper mapper;

    EventCodec(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    String kindOf(DragonEvent ev) {
        if (ev instanceof DragonEvent.Tamed)              return "TAMED";
        if (ev instanceof DragonEvent.Joined)             return "JOINED";
        if (ev instanceof DragonEvent.Despawned)          return "DESPAWNED";
        if (ev instanceof DragonEvent.Died)               return "DIED";
        if (ev instanceof DragonEvent.Restored)           return "RESTORED";
        if (ev instanceof DragonEvent.Renamed)            return "RENAMED";
        if (ev instanceof DragonEvent.OwnerChanged)       return "OWNER_CHANGED";
        if (ev instanceof DragonEvent.PersistenceForced)  return "PERSISTENCE_FORCED";
        if (ev instanceof DragonEvent.AdminAction)        return "ADMIN_ACTION";
        throw new IllegalArgumentException("Unknown DragonEvent subtype: " + ev.getClass());
    }

    String encodePayload(DragonEvent ev) {
        ObjectNode n = mapper.createObjectNode();
        if (ev instanceof DragonEvent.Tamed t) {
            n.put("ownerUuid", t.ownerUuid() == null ? null : t.ownerUuid().toString());
            n.put("species", t.species());
        } else if (ev instanceof DragonEvent.Joined j) {
            n.put("dimension", j.dimension());
            n.put("x", j.x()); n.put("y", j.y()); n.put("z", j.z());
        } else if (ev instanceof DragonEvent.Despawned d) {
            n.put("reason", d.reason());
            n.put("lastDimension", d.lastDimension());
            n.put("lastX", d.lastX()); n.put("lastY", d.lastY()); n.put("lastZ", d.lastZ());
        } else if (ev instanceof DragonEvent.Died d) {
            n.put("causeKey", d.causeKey());
            n.put("killerUuid", d.killerUuid() == null ? null : d.killerUuid().toString());
        } else if (ev instanceof DragonEvent.Restored r) {
            n.put("adminUuid", r.adminUuid() == null ? null : r.adminUuid().toString());
            n.put("dimension", r.dimension());
            n.put("x", r.x()); n.put("y", r.y()); n.put("z", r.z());
        } else if (ev instanceof DragonEvent.Renamed r) {
            n.put("oldName", r.oldName());
            n.put("newName", r.newName());
        } else if (ev instanceof DragonEvent.OwnerChanged o) {
            n.put("fromOwner", o.fromOwner() == null ? null : o.fromOwner().toString());
            n.put("toOwner",   o.toOwner()   == null ? null : o.toOwner().toString());
        } else if (ev instanceof DragonEvent.PersistenceForced p) {
            n.put("required", p.required());
        } else if (ev instanceof DragonEvent.AdminAction a) {
            n.put("adminUuid", a.adminUuid() == null ? null : a.adminUuid().toString());
            n.put("action", a.action());
            n.put("detail", a.detail());
        } else {
            throw new IllegalArgumentException("Unknown event: " + ev);
        }
        try {
            return mapper.writeValueAsString(n);
        } catch (IOException e) {
            throw new IllegalStateException("encode payload", e);
        }
    }

    DragonEvent decode(String kind, UUID entityUuid, long epochMs, String payloadJson) {
        try {
            ObjectNode n = (ObjectNode) mapper.readTree(payloadJson);
            return switch (kind) {
                case "TAMED" -> new DragonEvent.Tamed(entityUuid, epochMs,
                        readUuid(n, "ownerUuid"), str(n, "species"));
                case "JOINED" -> new DragonEvent.Joined(entityUuid, epochMs,
                        str(n, "dimension"), n.path("x").asDouble(),
                        n.path("y").asDouble(), n.path("z").asDouble());
                case "DESPAWNED" -> new DragonEvent.Despawned(entityUuid, epochMs,
                        str(n, "reason"), str(n, "lastDimension"),
                        n.path("lastX").asDouble(), n.path("lastY").asDouble(), n.path("lastZ").asDouble());
                case "DIED" -> new DragonEvent.Died(entityUuid, epochMs,
                        str(n, "causeKey"), readUuid(n, "killerUuid"));
                case "RESTORED" -> new DragonEvent.Restored(entityUuid, epochMs,
                        readUuid(n, "adminUuid"), str(n, "dimension"),
                        n.path("x").asDouble(), n.path("y").asDouble(), n.path("z").asDouble());
                case "RENAMED" -> new DragonEvent.Renamed(entityUuid, epochMs,
                        str(n, "oldName"), str(n, "newName"));
                case "OWNER_CHANGED" -> new DragonEvent.OwnerChanged(entityUuid, epochMs,
                        readUuid(n, "fromOwner"), readUuid(n, "toOwner"));
                case "PERSISTENCE_FORCED" -> new DragonEvent.PersistenceForced(entityUuid, epochMs,
                        n.path("required").asBoolean());
                case "ADMIN_ACTION" -> new DragonEvent.AdminAction(entityUuid, epochMs,
                        readUuid(n, "adminUuid"), str(n, "action"), str(n, "detail"));
                default -> throw new IllegalArgumentException("Unknown event kind: " + kind);
            };
        } catch (IOException e) {
            throw new IllegalStateException("decode event", e);
        }
    }

    private static String str(ObjectNode n, String k) {
        return n.hasNonNull(k) ? n.get(k).asText() : null;
    }

    private static UUID readUuid(ObjectNode n, String k) {
        return n.hasNonNull(k) ? UUID.fromString(n.get(k).asText()) : null;
    }
}
