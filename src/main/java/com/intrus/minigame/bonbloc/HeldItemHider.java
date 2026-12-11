package com.intrus.minigame.bonbloc;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.ProtocolLibrary;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;
import com.comphenix.protocol.wrappers.EnumWrappers;
import com.comphenix.protocol.wrappers.Pair;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

/**
 * Cache aux autres joueurs le bloc que tient un joueur de l'épreuve. L'intrus reçoit l'annonce avant les autres : un
 * bloc en main le trahirait. Le paquet d'équipement sortant est réécrit en « main vide » pour tout le monde sauf le
 * joueur lui-même (qui voit son bloc), donc le vrai bloc ne part jamais vers les autres clients. Les paquets partent
 * sur les threads réseau : l'ensemble des joueurs concernés est concurrent.
 */
public final class HeldItemHider extends PacketAdapter {

    private final Set<Integer> hidden = ConcurrentHashMap.newKeySet();
    private final EnumWrappers.ItemSlot slot;

    /** Cache la main principale (Le bon bloc, Infection). */
    public HeldItemHider(Plugin plugin) {
        this(plugin, EnumWrappers.ItemSlot.MAINHAND);
    }

    /** Cache l'objet de cet emplacement (Sumo : la seconde main de l'intrus). */
    public HeldItemHider(Plugin plugin, EnumWrappers.ItemSlot slot) {
        super(plugin, ListenerPriority.HIGH, PacketType.Play.Server.ENTITY_EQUIPMENT);
        this.slot = slot;
    }

    public void register() {
        ProtocolLibrary.getProtocolManager().addPacketListener(this);
    }

    /** À partir de maintenant, la main de ce joueur (identifiant d'entité) est vide pour les autres. */
    public void hide(int entityId) {
        hidden.add(entityId);
    }

    public void show(int entityId) {
        hidden.remove(entityId);
    }

    public void clear() {
        hidden.clear();
    }

    @Override
    public void onPacketSending(PacketEvent event) {
        int entityId = event.getPacket().getIntegers().read(0);
        if (!hidden.contains(entityId) || event.getPlayer().getEntityId() == entityId) {
            return;
        }
        PacketContainer packet = event.getPacket().deepClone();
        List<Pair<EnumWrappers.ItemSlot, ItemStack>> pairs = packet.getSlotStackPairLists().read(0);
        List<Pair<EnumWrappers.ItemSlot, ItemStack>> rewritten = new ArrayList<>(pairs.size());
        for (Pair<EnumWrappers.ItemSlot, ItemStack> pair : pairs) {
            rewritten.add(pair.getFirst() == slot
                    ? new Pair<>(slot, new ItemStack(Material.AIR))
                    : pair);
        }
        packet.getSlotStackPairLists().write(0, rewritten);
        event.setPacket(packet);
    }
}
