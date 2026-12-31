package dev.beasts.item;

import dev.beasts.Beasts;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

import java.util.LinkedHashMap;
import java.util.Map;

public final class Objetos {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Beasts.MODID);
    private static final DeferredRegister.Blocks BLOQUES = DeferredRegister.createBlocks(Beasts.MODID);

    private static final Tier COBRE = new SimpleTier(BlockTags.INCORRECT_FOR_STONE_TOOL, 190, 5.0F, 1.5F, 13, () -> Ingredient.of(Items.COPPER_INGOT));

    public static final DeferredItem<SwordItem> ESPADA_COBRE = ITEMS.register("copper_sword", () -> espada(COBRE, 3, new Item.Properties()));
    public static final DeferredBlock<MesaAfilado> BLOQUE_MESA = BLOQUES.register("sharpening_table",
            () -> new MesaAfilado(BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(3F, 6F).sound(SoundType.WOOD).noOcclusion()));
    public static final DeferredItem<BlockItem> MESA_AFILADO = ITEMS.registerSimpleBlockItem(BLOQUE_MESA);
    // Solo existen para dibujar lo que lanzan los mobs; no salen en el inventario creativo.
    public static final DeferredItem<Item> LANZA = ITEMS.registerItem("raigambre_lance", p -> new Item(p) {
        @Override
        public void appendHoverText(ItemStack s, TooltipContext c, java.util.List<net.minecraft.network.chat.Component> l, net.minecraft.world.item.TooltipFlag f) {
            l.add(net.minecraft.network.chat.Component.translatable("lance.beasts.forms").withStyle(net.minecraft.ChatFormatting.GRAY));
            for (int i = 0; i < 6; i++) l.add(net.minecraft.network.chat.Component.literal(" ").append(net.minecraft.network.chat.Component.translatable("lance.beasts.form." + i)).withStyle(e -> e.withColor(0x92F2C4)));
        }
    });
    public static final DeferredItem<Item> ESPINA = ITEMS.registerSimpleItem("raigambre_thorn");
    public static final DeferredItem<Item> RUEDA = ITEMS.registerSimpleItem("raigambre_wheel");
    public static final DeferredItem<Item> FLOR = ITEMS.registerSimpleItem("raigambre_flower");
    /** Metal de la Raigambre: sale del mineral de las raíces y se funde en lingotes. */
    public static final DeferredItem<Item> RAIGAMBRE_BRUTO = ITEMS.registerItem("raw_raigambre", Item::new, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).fireResistant());
    public static final DeferredItem<Item> LINGOTE = ITEMS.registerItem("raigambre_ingot", Item::new, new Item.Properties().rarity(net.minecraft.world.item.Rarity.RARE).fireResistant());
    /** La sueltan las alas del Rey Hada; en la mesa de herrería se cose al peto. */
    public static final DeferredItem<Item> CRONICA = ITEMS.registerItem("chronicle", CronicaItem::new, new Item.Properties().stacksTo(1).rarity(net.minecraft.world.item.Rarity.UNCOMMON));
    public static final DeferredItem<Item> MEMBRANA = ITEMS.registerItem("fairy_king_membrane", Item::new, new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant());
    public static final DeferredItem<Armadura> YELMO = pieza("raigambre_helmet", net.minecraft.world.item.ArmorItem.Type.HELMET, false), PETO = pieza("raigambre_chestplate", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, false),
            PETO_ALADO = pieza("winged_raigambre_chestplate", net.minecraft.world.item.ArmorItem.Type.CHESTPLATE, true), GREBAS = pieza("raigambre_leggings", net.minecraft.world.item.ArmorItem.Type.LEGGINGS, false), BOTAS = pieza("raigambre_boots", net.minecraft.world.item.ArmorItem.Type.BOOTS, false);

    private static DeferredItem<Armadura> pieza(String id, net.minecraft.world.item.ArmorItem.Type tipo, boolean alada) {
        return ITEMS.register(id, () -> new Armadura(Armadura.RAIGAMBRE, tipo, alada, new Item.Properties()));
    }

    /** Solo sirven para dibujar lo que aparece en el salón. */
    public static final DeferredItem<Item> CORAZON = ITEMS.registerSimpleItem("hall_heart");
    public static final DeferredItem<Item> CURA = ITEMS.registerSimpleItem("hall_healing_flower");
    public static final DeferredItem<Item> BOMBA = ITEMS.registerSimpleItem("hall_bomb_flower");
    public static final DeferredItem<Item> PETALO = ITEMS.registerSimpleItem("hall_petal");
    public static final DeferredItem<Item> RAMA = ITEMS.registerSimpleItem("hall_branch");
    public static final DeferredItem<Item> RAIZ = ITEMS.registerSimpleItem("raigambre_root_spike");
    public static final DeferredItem<Item> JABALINA = ITEMS.registerSimpleItem("javelin");
    public static final DeferredItem<Item> DIENTE_OGRO = ITEMS.registerSimpleItem("ogre_tooth");
    public static final DeferredItem<ArrowItem> FLECHA_DIENTE = ITEMS.register("ogre_tooth_arrow", () -> new FlechaDienteItem(new Item.Properties()));

    /** Material -> espada afilada, en orden de calidad. */
    public static final Map<String, DeferredItem<SwordItem>> AFILADAS = new LinkedHashMap<>();

    static {
        afilada("wooden", Tiers.WOOD, false);
        afilada("stone", Tiers.STONE, false);
        afilada("iron", Tiers.IRON, false);
        afilada("copper", COBRE, false);
        afilada("golden", Tiers.GOLD, false);
        afilada("diamond", Tiers.DIAMOND, false);
        afilada("netherite", Tiers.NETHERITE, true);
    }

    private static SwordItem espada(Tier nivel, int dano, Item.Properties p) {
        return new SwordItem(nivel, p.attributes(SwordItem.createAttributes(nivel, dano, -2.4F)));
    }

    // Una espada afilada hace 2 puntos más de daño que la normal.
    private static void afilada(String material, Tier nivel, boolean ignifuga) {
        AFILADAS.put(material, ITEMS.register("sharpened_" + material + "_sword",
                () -> espada(nivel, 5, ignifuga ? new Item.Properties().fireResistant() : new Item.Properties())));
    }

    /** "iron_axe" -> hacha de hierro afilada. Con ellas se saca el metal de las raíces. */
    public static final Map<String, DeferredItem<? extends net.minecraft.world.item.DiggerItem>> UTILES = new LinkedHashMap<>();
    private static final Map<Item, String> UTIL_DE = new java.util.HashMap<>();

    static {
        util("wooden", Tiers.WOOD, 6, -3.2F, Items.WOODEN_AXE, Items.WOODEN_PICKAXE);
        util("stone", Tiers.STONE, 7, -3.2F, Items.STONE_AXE, Items.STONE_PICKAXE);
        util("iron", Tiers.IRON, 6, -3.1F, Items.IRON_AXE, Items.IRON_PICKAXE);
        util("golden", Tiers.GOLD, 6, -3, Items.GOLDEN_AXE, Items.GOLDEN_PICKAXE);
        util("diamond", Tiers.DIAMOND, 5, -3, Items.DIAMOND_AXE, Items.DIAMOND_PICKAXE);
        util("netherite", Tiers.NETHERITE, 5, -3, Items.NETHERITE_AXE, Items.NETHERITE_PICKAXE);
    }

    // Afilados cortan un 35 % más rápido, duran un poco más y hacen un punto más de daño.
    private static void util(String material, Tiers t, float dano, float ritmo, Item hacha, Item pico) {
        Tier filo = new SimpleTier(t.getIncorrectBlocksForDrops(), t.getUses() * 5 / 4, t.getSpeed() * 1.35F, t.getAttackDamageBonus(), t.getEnchantmentValue(), t::getRepairIngredient);
        java.util.function.Supplier<Item.Properties> p = () -> t == Tiers.NETHERITE ? new Item.Properties().fireResistant() : new Item.Properties();
        UTILES.put(material + "_axe", ITEMS.register("sharpened_" + material + "_axe", () -> new net.minecraft.world.item.AxeItem(filo, p.get().attributes(net.minecraft.world.item.DiggerItem.createAttributes(filo, dano + 1, ritmo)))));
        UTILES.put(material + "_pickaxe", ITEMS.register("sharpened_" + material + "_pickaxe", () -> new net.minecraft.world.item.PickaxeItem(filo, p.get().attributes(net.minecraft.world.item.DiggerItem.createAttributes(filo, 2, -2.8F)))));
        UTIL_DE.put(hacha, material + "_axe");
        UTIL_DE.put(pico, material + "_pickaxe");
    }

    /** Lo que se afila en la mesa: 0 espada, 1 hacha, 2 pico. */
    public static int tipo(ItemStack s) {
        return s.getItem() instanceof net.minecraft.world.item.AxeItem ? 1 : s.getItem() instanceof net.minecraft.world.item.PickaxeItem ? 2 : 0;
    }

    /** El material de una herramienta sin afilar. */
    public static String materialDe(ItemStack s) {
        String u = UTIL_DE.get(s.getItem());
        if (u != null) return u.substring(0, u.indexOf('_'));
        Item a = afiladaDe(s);
        return AFILADAS.entrySet().stream().filter(e -> e.getValue().get() == a).map(Map.Entry::getKey).findFirst().orElse("iron");
    }

    /** Un filo perfecto pega un punto más; en hachas y picos, además, corta mucho más rápido. */
    public static net.minecraft.world.item.component.ItemAttributeModifiers perfecta(ItemStack s) {
        if (s.getItem() instanceof SwordItem e) return SwordItem.createAttributes(e.getTier(), 6, -2.4F);
        var mano = net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND;
        var suma = net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;
        return s.getAttributeModifiers()
                .withModifierAdded(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Beasts.id("perfect_edge"), 1, suma), mano)
                .withModifierAdded(net.minecraft.world.entity.ai.attributes.Attributes.MINING_EFFICIENCY, new net.minecraft.world.entity.ai.attributes.AttributeModifier(Beasts.id("perfect_edge"), 8, suma), mano);
    }

    public static boolean esAfilada(ItemStack s) {
        return AFILADAS.values().stream().anyMatch(e -> s.is(e.get()));
    }

    public static boolean esEspada(ItemStack s) {
        return s.getItem() instanceof SwordItem || s.is(ItemTags.SWORDS);
    }

    /** La versión afilada de una espada normal, o null si no la tiene. */
    public static Item afiladaDe(ItemStack s) {
        Item base = s.getItem();
        if (UTIL_DE.containsKey(base)) return UTILES.get(UTIL_DE.get(base)).get();
        String material = base == Items.WOODEN_SWORD ? "wooden" : base == Items.STONE_SWORD ? "stone"
                : base == Items.IRON_SWORD ? "iron" : base == ESPADA_COBRE.get() ? "copper"
                : base == Items.GOLDEN_SWORD ? "golden" : base == Items.DIAMOND_SWORD ? "diamond"
                : base == Items.NETHERITE_SWORD ? "netherite" : null;
        return material == null ? null : AFILADAS.get(material).get();
    }

    /** Cuanto mejor la espada, más difícil afilarla. */
    public static int dificultad(ItemStack s) {
        Item i = s.getItem();
        if (UTIL_DE.containsKey(i)) return switch (materialDe(s)) {
            case "netherite" -> 6;
            case "diamond" -> 5;
            case "iron" -> 3;
            case "wooden" -> 0;
            default -> 1;
        };
        return i == Items.NETHERITE_SWORD ? 6 : i == Items.DIAMOND_SWORD ? 5 : i == Items.IRON_SWORD ? 3
                : i == ESPADA_COBRE.get() ? 2 : i == Items.WOODEN_SWORD ? 0 : 1;
    }

    public static void registrar(IEventBus bus) {
        Armadura.MATERIALES.register(bus);
        ITEMS.register(bus);
        BLOQUES.register(bus);
    }
}
