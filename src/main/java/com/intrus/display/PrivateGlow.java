package com.intrus.display;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.logging.Logger;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

/**
 * Contour lumineux d'une entité visible par un seul joueur : le serveur n'a pas d'API pour ça, on envoie donc à ce
 * joueur seul un paquet de données d'entité où le drapeau « lumineux » est levé (ou baissé). La couleur du contour
 * est celle de l'équipe de l'entité. Passe par la réflexion sur le serveur (noms Mojang) ; si une version change ces
 * classes, la fonction se désactive avec un avertissement au lieu de casser la partie.
 */
final class PrivateGlow {

    private static final int FLAG_FIRE = 0x01;
    private static final int FLAG_SNEAKING = 0x02;
    private static final int FLAG_SPRINTING = 0x08;
    private static final int FLAG_SWIMMING = 0x10;
    private static final int FLAG_INVISIBLE = 0x20;
    private static final int FLAG_GLOWING = 0x40;
    private static final int FLAG_GLIDING = 0x80;

    private final Logger log;
    private boolean broken;
    private Constructor<?> packetConstructor;
    private Constructor<?> valueConstructor;
    private Object byteSerializer;
    private Method getHandle;
    private Field connectionField;
    private Method send;

    PrivateGlow(Logger log) {
        this.log = log;
    }

    /** Montre ou cache à {@code viewer} le contour de {@code target}. */
    void set(Player viewer, Entity target, boolean glowing) {
        if (broken) {
            return;
        }
        try {
            init(viewer);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // Classes ou noms introuvables : cette version du serveur n'est pas prise en charge, on abandonne.
            broken = true;
            log.warning("Contour d'accusation indisponible sur cette version du serveur : " + e);
            return;
        }
        try {
            int flags = flags(target) | (glowing ? FLAG_GLOWING : 0);
            Object value = valueConstructor.newInstance(0, byteSerializer, (byte) flags);
            Object packet = packetConstructor.newInstance(target.getEntityId(), List.of(value));
            Object connection = connectionField.get(getHandle.invoke(viewer));
            if (connection != null) {
                send.invoke(connection, packet);
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            // Erreur passagère (joueur qui se déconnecte à cet instant) : on ignore cet envoi seulement.
            log.fine("Contour d'accusation non envoyé à " + viewer.getName() + " : " + e);
        }
    }

    /** Les drapeaux communs du serveur, sans le contour : on ne doit pas effacer accroupi, sprint, etc. */
    private static int flags(Entity target) {
        int flags = target.isGlowing() ? FLAG_GLOWING : 0; // un vrai contour du serveur (équipe rouge) reste allumé
        if (target.getFireTicks() > 0) {
            flags |= FLAG_FIRE;
        }
        if (target instanceof Player p && p.isSneaking()) {
            flags |= FLAG_SNEAKING;
        }
        if (target instanceof Player p && p.isSprinting()) {
            flags |= FLAG_SPRINTING;
        }
        if (target.isInvisible()) {
            flags |= FLAG_INVISIBLE;
        }
        if (target instanceof LivingEntity living) {
            if (living.isSwimming()) {
                flags |= FLAG_SWIMMING;
            }
            if (living.isGliding()) {
                flags |= FLAG_GLIDING;
            }
        }
        return flags;
    }

    private void init(Player viewer) throws ReflectiveOperationException {
        if (packetConstructor != null) {
            return;
        }
        Class<?> dataValue = Class.forName("net.minecraft.network.syncher.SynchedEntityData$DataValue");
        Class<?> serializers = Class.forName("net.minecraft.network.syncher.EntityDataSerializers");
        Class<?> packet = Class.forName("net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket");
        byteSerializer = serializers.getField("BYTE").get(null);
        valueConstructor = constructorWith(dataValue, 3);
        packetConstructor = constructorWith(packet, 2);
        getHandle = viewer.getClass().getMethod("getHandle");
        Class<?> handleType = getHandle.getReturnType();
        connectionField = handleType.getField("connection");
        send = null;
        for (Method m : connectionField.getType().getMethods()) {
            if (m.getName().equals("send") && m.getParameterCount() == 1) {
                send = m;
                break;
            }
        }
        if (send == null) {
            packetConstructor = null;
            throw new NoSuchMethodException("send");
        }
    }

    private static Constructor<?> constructorWith(Class<?> type, int parameters) throws NoSuchMethodException {
        for (Constructor<?> c : type.getConstructors()) {
            if (c.getParameterCount() == parameters) {
                return c;
            }
        }
        throw new NoSuchMethodException(type.getName() + " (" + parameters + " paramètres)");
    }
}
