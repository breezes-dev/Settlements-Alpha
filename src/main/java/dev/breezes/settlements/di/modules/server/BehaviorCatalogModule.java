package dev.breezes.settlements.di.modules.server;

import dagger.Module;
import dagger.Provides;
import dagger.multibindings.IntoSet;
import dev.breezes.settlements.application.ai.behavior.runtime.BehaviorSupport;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.BreedAnimalsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.BreedAnimalsConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.BreedSpecies;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.DyeSheepBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.DyeSheepConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.ShearSheepBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.ShearSheepConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameCatBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameCatConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameWolfBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.TameWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.butchering.ButcherLivestockBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.butchering.ButcherLivestockConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.feeding.FeedWolfBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.feeding.FeedWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.milking.MilkCowBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.milking.MilkCowConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming.NamePetBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.naming.NamePetConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting.PetAnimalBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.petting.PetAnimalConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.washing.WashWolfBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.animals.washing.WashWolfConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.ChartRaidersBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.ChartRaidersConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.MarkRaidWaveBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.MarkRaidWaveConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.SurveyLandscapeBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cartographer.SurveyLandscapeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.FeedAlchemicalSlimeBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.SummonAlchemicalSlimeBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cleric.SummonAlchemicalSlimeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cooking.smokemeat.SmokeMeatBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.cooking.smokemeat.SmokeMeatConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship.CourtshipAcceptBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship.CourtshipInitiateBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship.CourtshipInitiateConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.courtship.CourtshipPresenter;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.crafting.CraftGoodsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.crafting.CraftGoodsConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.crafting.CutStoneBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.crafting.CutStoneConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.donation.DonateEmeraldsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.donation.DonationConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.donation.DonationPresenter;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.donation.DonationScanner;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.enchanting.EnchantItemBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.enchanting.EnchantItemConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.CollectHoneyBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.CollectHoneyConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.CultivatePlotBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.CultivatePlotConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestHoneycombBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestHoneycombConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestMelonBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestMelonConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestNetherWartBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestNetherWartConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestOreBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestOreConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestPumpkinBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestPumpkinConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestRipeCropsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestRipeCropsConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestSugarCaneBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestSugarCaneConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestSweetBerriesBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.farming.HarvestSweetBerriesConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.fishing.FishingBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.fishing.FishingConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.forge.ForgeToolBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.forge.ForgeToolConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.hunger.EatFoodBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.hunger.MealPresenter;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.idle.WalkDogBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.idle.WalkDogConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.cleancauldron.CleanCauldronBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.cleancauldron.CleanCauldronConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.dyeleather.DyeLeatherBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.dyeleather.DyeLeatherConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.washleather.WashLeatherBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.leatherworking.washleather.WashLeatherConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.librarian.BindVexesBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.librarian.BindVexesConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.logistics.CollectDemandedItemBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.logistics.ManageChestsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.logistics.RetrieveProjectilesBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.CarveTuffieBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.CarveTuffieConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.ExcavateSubstrateBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.mason.ExcavateSubstrateConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit.ChaseChickensBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit.ChaseChickensConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit.RingBellBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit.RingBellConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.nitwit.ThrowEggsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.scavenge.ScavengeBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.scavenge.ScavengeConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.smelting.blastore.BlastOreBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.smelting.blastore.BlastOreConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.HealingScanner;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.RepairIronGolemBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.RepairIronGolemConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.ThrowPotionsBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.support.ThrowPotionsConfig;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.trading.PartnerScanner;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.trading.TradeAcceptBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.trading.TradeInitiateBehavior;
import dev.breezes.settlements.application.ai.behavior.usecases.villager.trading.TradeSessionPresenter;
import dev.breezes.settlements.application.ai.courtship.BedReservationService;
import dev.breezes.settlements.application.ai.courtship.CourtshipChoreographyLibrary;
import dev.breezes.settlements.application.ai.courtship.CourtshipSelfMemoryRecorder;
import dev.breezes.settlements.application.ai.courtship.CourtshipSessionRegistry;
import dev.breezes.settlements.application.ai.raid.RaidWaveMarkRegistry;
import dev.breezes.settlements.application.ai.trading.NegotiationEngine;
import dev.breezes.settlements.application.ai.trading.TradeExecutor;
import dev.breezes.settlements.application.ai.trading.TradeSessionRegistry;
import dev.breezes.settlements.application.ai.trading.TradingConfig;
import dev.breezes.settlements.application.economy.VillagerWallet;
import dev.breezes.settlements.application.economy.catalog.TradePriceResolver;
import dev.breezes.settlements.application.enchanting.engine.EnchantmentEngine;
import dev.breezes.settlements.application.settlement.membership.SettlementMembershipService;
import dev.breezes.settlements.di.catalog.BehaviorCatalogEntry;
import dev.breezes.settlements.domain.ai.catalog.BehaviorCategory;
import dev.breezes.settlements.domain.ai.catalog.BehaviorChannel;
import dev.breezes.settlements.domain.ai.catalog.BehaviorDisplayMetadata;
import dev.breezes.settlements.domain.ai.catalog.BehaviorKey;
import dev.breezes.settlements.domain.ai.catalog.BehaviorPlanningMetadata;
import dev.breezes.settlements.domain.ai.catalog.WorkIntensity;
import dev.breezes.settlements.domain.ai.planning.invocation.InvocationUse;
import dev.breezes.settlements.domain.animation.BindVexesAnimations;
import dev.breezes.settlements.domain.animation.CartographerAnimations;
import dev.breezes.settlements.domain.crafting.catalog.CraftCatalogRegistry;
import dev.breezes.settlements.domain.economy.catalog.TradeCatalogRegistry;
import dev.breezes.settlements.domain.farming.CultivationCropRegistry;
import dev.breezes.settlements.domain.forge.catalog.ForgeCatalogRegistry;
import dev.breezes.settlements.domain.smelting.catalog.BlastOreRecipeRegistry;
import dev.breezes.settlements.domain.tags.SettlementsEntityTypeTags;
import dev.breezes.settlements.domain.time.ClockTicks;
import dev.breezes.settlements.infrastructure.minecraft.data.animal.ButcherableAnimalDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.farming.hive.CollectHoneyYieldDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.farming.hive.HarvestHoneycombYieldDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.mason.ExcavateSubstrateYieldDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.naming.PetNamePoolDataManager;
import dev.breezes.settlements.infrastructure.minecraft.data.scavenge.ScavengeYieldDataManager;
import dev.breezes.settlements.infrastructure.minecraft.entities.villager.BaseVillager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.item.Items;

/**
 * Registers all behavior variants as {@link BehaviorCatalogEntry} Dagger multibindings.
 * <p>
 * One method per behavior variant. Parameterized variants that share an implementation class
 * (e.g. breed_pigs / breed_chickens / breed_cows all use {@link BreedAnimalsBehavior}) get
 * separate methods — the factory lambda closes over the species-specific config.
 * <p>
 * Which professions use which behaviors is NOT declared here. That mapping lives in {@link PoolModule}.
 * <p>
 * To add a new behavior: add one {@code @Provides @IntoSet} method here and a key constant
 * to {@link BehaviorKey}. Then add the key to the relevant profession pool(s) in {@link PoolModule}.
 */
@Module
public final class BehaviorCatalogModule {

    // Universal

    @Provides
    @IntoSet
    static BehaviorCatalogEntry manageChests(BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.MANAGE_CHESTS)
                        .displayName("Manage Chests")
                        .description("Fetch needed items and deposit surplus across nearby village chests")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .maxRunDuration(ClockTicks.seconds(150))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.MANAGE_CHESTS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("chest"))
                        .build())
                .factory(request -> new ManageChestsBehavior(support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry collectDemandedItem(BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.COLLECT_DEMANDED_ITEM)
                        .displayName("Collect Items")
                        .description("Pick up a wanted item dropped nearby")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(15).asGameTicks())
                        .maxRunDuration(CollectDemandedItemBehavior.MAX_RUN_DURATION)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.COLLECT_DEMANDED_ITEM.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("hopper"))
                        .build())
                .factory(request -> new CollectDemandedItemBehavior(support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry retrieveProjectiles(BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.RETRIEVE_PROJECTILES)
                        .displayName("Retrieve Projectiles")
                        .description("Collect stuck arrows and bolts nearby")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .maxRunDuration(ClockTicks.minutes(2))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.RETRIEVE_PROJECTILES.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("arrow"))
                        .build())
                .factory(request -> new RetrieveProjectilesBehavior(support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry eatFood(BehaviorSupport support, MealPresenter presenter) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.EAT_FOOD)
                        .displayName("Eat Food")
                        .description("Have a meal -- eats and heals when it helps, otherwise just takes the break")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(5).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.EAT_FOOD.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("bread"))
                        .build())
                .factory(request -> new EatFoodBehavior(support, presenter))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry tradeInitiate(TradingConfig config,
                                              BehaviorSupport support,
                                              TradeSessionRegistry sessionRegistry,
                                              TradeCatalogRegistry tradeCatalogRegistry,
                                              TradePriceResolver tradePriceResolver,
                                              VillagerWallet villagerWallet,
                                              TradeExecutor tradeExecutor,
                                              TradeSessionPresenter tradeSessionPresenter,
                                              PartnerScanner partnerScanner,
                                              NegotiationEngine negotiationEngine) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.TRADE_INITIATE)
                        .displayName("Initiate Trade")
                        .description("Seek a nearby villager and propose a trade session")
                        .category(BehaviorCategory.SOCIAL)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.SOCIAL)
                        .estimatedDuration(ClockTicks.seconds(35).asGameTicks())
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.TRADE_INITIATE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("emerald"))
                        .build())
                .factory(request -> new TradeInitiateBehavior(config, support, sessionRegistry, tradeCatalogRegistry,
                        tradePriceResolver, villagerWallet, tradeExecutor, tradeSessionPresenter, partnerScanner,
                        negotiationEngine))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry tradeAccept(TradingConfig config,
                                            BehaviorSupport support,
                                            TradeSessionRegistry sessionRegistry,
                                            TradeSessionPresenter tradeSessionPresenter) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.TRADE_ACCEPT)
                        .displayName("Accept Trade")
                        .description("Accept an incoming trade invitation from another villager")
                        .category(BehaviorCategory.SOCIAL)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.SOCIAL)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.TRADE_ACCEPT.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("emerald"))
                        .build())
                .factory(request -> new TradeAcceptBehavior(config, support, sessionRegistry, tradeSessionPresenter))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry courtshipInitiate(CourtshipInitiateConfig config,
                                                  BehaviorSupport support,
                                                  CourtshipSessionRegistry courtshipSessionRegistry,
                                                  BedReservationService bedReservationService,
                                                  CourtshipPresenter courtshipPresenter,
                                                  CourtshipChoreographyLibrary choreographyLibrary,
                                                  CourtshipSelfMemoryRecorder selfMemoryRecorder,
                                                  SettlementMembershipService membershipService) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.COURTSHIP_INITIATE)
                        .displayName("Initiate Courtship")
                        .description("Seek a nearby willing villager and initiate courtship")
                        .category(BehaviorCategory.SOCIAL)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.SOCIAL)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.COURTSHIP_INITIATE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("poppy"))
                        .build())
                .factory(request -> new CourtshipInitiateBehavior(config, support, courtshipSessionRegistry,
                        bedReservationService, courtshipPresenter, choreographyLibrary, selfMemoryRecorder,
                        membershipService))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry courtshipAccept(BehaviorSupport support,
                                                CourtshipSessionRegistry courtshipSessionRegistry,
                                                CourtshipPresenter courtshipPresenter,
                                                CourtshipChoreographyLibrary choreographyLibrary) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.COURTSHIP_ACCEPT)
                        .displayName("Accept Courtship")
                        .description("Accept an incoming courtship invitation from another villager")
                        .category(BehaviorCategory.SOCIAL)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.SOCIAL)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.COURTSHIP_ACCEPT.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("poppy"))
                        .build())
                .factory(request -> new CourtshipAcceptBehavior(support, courtshipSessionRegistry,
                        courtshipPresenter, choreographyLibrary))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry donateEmeralds(DonationConfig config,
                                               BehaviorSupport support,
                                               DonationScanner scanner,
                                               DonationPresenter presenter,
                                               VillagerWallet wallet) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.DONATE_EMERALDS)
                        .displayName("Donate Emeralds")
                        .description("Seek a nearby destitute neighbor and gift them a few emeralds")
                        .category(BehaviorCategory.SOCIAL)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.SOCIAL)
                        .estimatedDuration(ClockTicks.seconds(10).asGameTicks())
                        .planUse(InvocationUse.SITUATIONAL)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.DONATE_EMERALDS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("emerald"))
                        .build())
                .factory(request -> new DonateEmeraldsBehavior(config, support, scanner, presenter, wallet,
                        request.selectedTarget() instanceof BaseVillager recipient ? recipient : null))
                .build();
    }

    // Village support

    @Provides
    @IntoSet
    static BehaviorCatalogEntry repairIronGolem(RepairIronGolemConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.REPAIR_IRON_GOLEM)
                        .displayName("Repair Iron Golem")
                        .description("Apply iron ingots to repair the village's iron golem")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.REPAIR_IRON_GOLEM.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("iron_ingot"))
                        .build())
                .factory(request -> new RepairIronGolemBehavior(config, support,
                        request.selectedTarget() instanceof IronGolem ironGolem ? ironGolem : null))
                .build();
    }

    // Smithing

    @Provides
    @IntoSet
    static BehaviorCatalogEntry blastOre(BlastOreConfig config, BehaviorSupport support, BlastOreRecipeRegistry recipeRegistry) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BLAST_ORE)
                        .displayName("Blast Ore")
                        .description("Smelt ore in a blast furnace")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BLAST_ORE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("blast_furnace"))
                        .build())
                .factory(request -> new BlastOreBehavior(config, support, recipeRegistry))
                .build();
    }

    // Butchering

    @Provides
    @IntoSet
    static BehaviorCatalogEntry smokeMeat(SmokeMeatConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.SMOKE_MEAT)
                        .displayName("Smoke Meat")
                        .description("Cook raw meat in the smoker")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.SMOKE_MEAT.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("smoker"))
                        .build())
                .factory(request -> new SmokeMeatBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry butcherLivestock(ButcherLivestockConfig config, ButcherableAnimalDataManager animalDataManager, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BUTCHER_LIVESTOCK)
                        .displayName("Butcher Livestock")
                        .description("Slaughter mature livestock for meat")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BUTCHER_LIVESTOCK.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("iron_axe"))
                        .build())
                .factory(request -> new ButcherLivestockBehavior(config, animalDataManager, support))
                .build();
    }

    // Cleric

    @Provides
    @IntoSet
    static BehaviorCatalogEntry throwPotions(ThrowPotionsConfig config, BehaviorSupport support, HealingScanner scanner) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.THROW_POTIONS)
                        .displayName("Throw Potions")
                        .description("Throw splash healing potions at hurt nearby villagers, traders, and friendly players")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.SITUATIONAL)
                        .targetEligibilityTag(SettlementsEntityTypeTags.HEALING_RECIPIENTS)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.THROW_POTIONS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("splash_potion"))
                        .build())
                .factory(request -> new ThrowPotionsBehavior(config, support, scanner, request.selectedTarget()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestNetherWart(HarvestNetherWartConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_NETHER_WART)
                        .displayName("Harvest Nether Wart")
                        .description("Harvest mature nether wart from soul sand")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_NETHER_WART.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("nether_wart"))
                        .build())
                .factory(request -> new HarvestNetherWartBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry summonAlchemicalSlime(SummonAlchemicalSlimeConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.SUMMON_ALCHEMICAL_SLIME)
                        .displayName("Summon Alchemical Slime")
                        .description("Brew an alchemical slime in a borrowed cauldron")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(15).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.SUMMON_ALCHEMICAL_SLIME.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("slime_ball"))
                        .build())
                .factory(request -> new SummonAlchemicalSlimeBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry feedAlchemicalSlime(BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.FEED_ALCHEMICAL_SLIME)
                        .displayName("Feed Alchemical Slime")
                        .description("Toss a slime ball to a nearby owned alchemical slime so it grows stronger")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(10).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.FEED_ALCHEMICAL_SLIME.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("slime_ball"))
                        .build())
                .factory(request -> new FeedAlchemicalSlimeBehavior(support))
                .build();
    }

    // Farming

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestSugarCane(HarvestSugarCaneConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_SUGARCANE)
                        .displayName("Harvest Sugar Cane")
                        .description("Cut mature sugarcane from nearby fields")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_SUGARCANE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("sugar_cane"))
                        .build())
                .factory(request -> new HarvestSugarCaneBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry collectHoney(CollectHoneyConfig config,
                                             BehaviorSupport support,
                                             CollectHoneyYieldDataManager yieldData) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.COLLECT_HONEY)
                        .displayName("Collect Honey")
                        .description("Collect honey bottles from full beehives")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.COLLECT_HONEY.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("honey_bottle"))
                        .build())
                .factory(request -> new CollectHoneyBehavior(config, support, yieldData))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestHoneycomb(HarvestHoneycombConfig config,
                                                 BehaviorSupport support,
                                                 HarvestHoneycombYieldDataManager yieldData) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_HONEYCOMB)
                        .displayName("Harvest Honeycomb")
                        .description("Scrape honeycomb from full beehives using shears")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_HONEYCOMB.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("honeycomb"))
                        .build())
                .factory(request -> new HarvestHoneycombBehavior(config, support, yieldData))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestPumpkin(HarvestPumpkinConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_PUMPKIN)
                        .displayName("Harvest Pumpkin")
                        .description("Harvest ripe pumpkins from nearby stems")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_PUMPKIN.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("pumpkin"))
                        .build())
                .factory(request -> new HarvestPumpkinBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestMelon(HarvestMelonConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_MELON)
                        .displayName("Harvest Melon")
                        .description("Harvest ripe melons from nearby stems")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_MELON.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("melon"))
                        .build())
                .factory(request -> new HarvestMelonBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestSweetBerries(HarvestSweetBerriesConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_SWEET_BERRIES)
                        .displayName("Harvest Sweet Berries")
                        .description("Pick ripe sweet berries from nearby bushes")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_SWEET_BERRIES.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("sweet_berries"))
                        .build())
                .factory(request -> new HarvestSweetBerriesBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestRipeCrops(HarvestRipeCropsConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_RIPE_CROPS)
                        .displayName("Harvest Ripe Crops")
                        .description("Harvest ripe crops from nearby farmland")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_RIPE_CROPS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("wheat"))
                        .build())
                .factory(request -> new HarvestRipeCropsBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry cultivatePlot(CultivatePlotConfig config,
                                              BehaviorSupport support,
                                              CultivationCropRegistry cropRegistry) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CULTIVATE_PLOT)
                        .displayName("Cultivate Plot")
                        .description("Till soil and plant seeds in a Cultivation zone")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(60).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .maxRunDuration(ClockTicks.seconds(180))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CULTIVATE_PLOT.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("iron_hoe"))
                        .build())
                .factory(request -> new CultivatePlotBehavior(config, support, cropRegistry))
                .build();
    }

    // Animal handling

    @Provides
    @IntoSet
    static BehaviorCatalogEntry milkCow(MilkCowConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.MILK_COW)
                        .displayName("Milk Cow")
                        .description("Milk nearby cows using a bucket")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.MILK_COW.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("milk_bucket"))
                        .build())
                .factory(request -> new MilkCowBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry breedChickens(BreedAnimalsConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BREED_CHICKENS)
                        .displayName("Breed Chickens")
                        .description("Feed and breed nearby chickens to grow the flock")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BREED_CHICKENS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("chicken_spawn_egg"))
                        .build())
                .factory(request -> new BreedAnimalsBehavior(config, support, BreedSpecies.builder()
                        .type(EntityType.CHICKEN)
                        .foodTag(ItemTags.CHICKEN_FOOD)
                        .canonicalFood(Items.WHEAT_SEEDS)
                        .build()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry breedCows(BreedAnimalsConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BREED_COWS)
                        .displayName("Breed Cows")
                        .description("Feed and breed nearby cows to grow the herd")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BREED_COWS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("cow_spawn_egg"))
                        .build())
                .factory(request -> new BreedAnimalsBehavior(config, support, BreedSpecies.builder()
                        .type(EntityType.COW)
                        .foodTag(ItemTags.COW_FOOD)
                        .canonicalFood(Items.WHEAT)
                        .build()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry breedPigs(BreedAnimalsConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BREED_PIGS)
                        .displayName("Breed Pigs")
                        .description("Feed and breed nearby pigs to grow the herd")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BREED_PIGS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("pig_spawn_egg"))
                        .build())
                .factory(request -> new BreedAnimalsBehavior(config, support, BreedSpecies.builder()
                        .type(EntityType.PIG)
                        .foodTag(ItemTags.PIG_FOOD)
                        .canonicalFood(Items.CARROT)
                        .build()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry breedSheep(BreedAnimalsConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BREED_SHEEP)
                        .displayName("Breed Sheep")
                        .description("Feed and breed nearby sheep to grow the herd")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BREED_SHEEP.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("sheep_spawn_egg"))
                        .build())
                .factory(request -> new BreedAnimalsBehavior(config, support, BreedSpecies.builder()
                        .type(EntityType.SHEEP)
                        .foodTag(ItemTags.SHEEP_FOOD)
                        .canonicalFood(Items.WHEAT)
                        .build()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry tameWolf(TameWolfConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.TAME_WOLF)
                        .displayName("Tame Wolf")
                        .description("Offer bones to a nearby wild wolf to tame it")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.TAME_WOLF.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("bone"))
                        .build())
                .factory(request -> new TameWolfBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry tameCat(TameCatConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.TAME_CAT)
                        .displayName("Tame Cat")
                        .description("Offer raw fish to a nearby stray cat to tame it")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.TAME_CAT.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("cod"))
                        .build())
                .factory(request -> new TameCatBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry shearSheep(ShearSheepConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.SHEAR_SHEEP)
                        .displayName("Shear Sheep")
                        .description("Shear wool from nearby sheep using shears")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.SHEAR_SHEEP.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("shears"))
                        .build())
                .factory(request -> new ShearSheepBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry dyeSheep(DyeSheepConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.DYE_SHEEP)
                        .displayName("Dye Sheep")
                        .description("Colors nearby sheep using carried dyes")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.DYE_SHEEP.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("red_dye"))
                        .build())
                .factory(request -> new DyeSheepBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry feedWolf(FeedWolfConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.FEED_WOLF)
                        .displayName("Feed Wolf")
                        .description("Offer meat to a nearby owned wolf to restore its health")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(10).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.FEED_WOLF.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("cooked_beef"))
                        .build())
                .factory(request -> new FeedWolfBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry washWolf(WashWolfConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.WASH_WOLF)
                        .displayName("Wash Dog")
                        .description("Wash and dry an owned dog")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(10).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.WASH_WOLF.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("water_bucket"))
                        .build())
                .factory(request -> new WashWolfBehavior(config, support))
                .build();
    }

    // Cartographer

    @Provides
    @IntoSet
    static BehaviorCatalogEntry surveyLandscape(SurveyLandscapeConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.SURVEY_LANDSCAPE)
                        .displayName("Survey Landscape")
                        .description("Travel to a distant point and survey the landscape")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.SURVEY_LANDSCAPE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("map"))
                        .build())
                .factory(request -> new SurveyLandscapeBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry chartRaiders(ChartRaidersConfig config, BehaviorSupport support) {
        ClockTicks sketch = ClockTicks.of(CartographerAnimations.MARK_DURATION_TICKS);
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CHART_RAIDERS)
                        .displayName("Chart Raiders")
                        .description("Sketch the raid's raiders onto a map so they glow")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(sketch.asGameTicks())
                        .maxRunDuration(ClockTicks.of(sketch.getTicks() * 2))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CHART_RAIDERS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("compass"))
                        .build())
                .factory(request -> new ChartRaidersBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry markRaidWave(MarkRaidWaveConfig config,
                                             RaidWaveMarkRegistry marks,
                                             BehaviorSupport support) {
        ClockTicks sighting = CartographerAnimations.SIGHT_DURATION;
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.MARK_RAID_WAVE)
                        .displayName("Mark Raid Wave")
                        .description("Sight the next raid wave's selected spawn point through a spyglass")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(sighting.asGameTicks())
                        .maxRunDuration(ClockTicks.of(sighting.getTicks() * 2))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.MARK_RAID_WAVE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("spyglass"))
                        .build())
                .factory(request -> new MarkRaidWaveBehavior(config, marks, support))
                .build();
    }

    // Fishing

    @Provides
    @IntoSet
    static BehaviorCatalogEntry fishing(FishingConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.FISHING)
                        .displayName("Go Fishing")
                        .description("Cast a fishing rod and wait for a catch")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.FISHING.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("fishing_rod"))
                        .build())
                .factory(request -> new FishingBehavior(config, support))
                .build();
    }

    // Crafting / Mason

    @Provides
    @IntoSet
    static BehaviorCatalogEntry cutStone(CutStoneConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CUT_STONE)
                        .displayName("Cut Stone")
                        .description("Shape stone blocks at the stonecutter")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CUT_STONE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("stonecutter"))
                        .build())
                .factory(request -> new CutStoneBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry craftGoods(CraftGoodsConfig config,
                                           BehaviorSupport support,
                                           CraftCatalogRegistry craftCatalog,
                                           TradeCatalogRegistry tradeCatalog,
                                           VillagerWallet wallet) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CRAFT_GOODS)
                        .displayName("Craft Goods")
                        .description("Turn raw materials into finished goods at the profession workstation")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CRAFT_GOODS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("crafting_table"))
                        .build())
                .factory(request -> new CraftGoodsBehavior(config, support, craftCatalog, tradeCatalog, wallet))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry forgeTool(ForgeToolConfig config,
                                          BehaviorSupport support,
                                          ForgeCatalogRegistry forgeCatalog,
                                          TradeCatalogRegistry tradeCatalog,
                                          VillagerWallet wallet) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.FORGE_TOOL)
                        .displayName("Forge Tools")
                        .description("Forge tools at the anvil or smithing table")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.FORGE_TOOL.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("anvil"))
                        .build())
                .factory(request -> new ForgeToolBehavior(config, support, forgeCatalog, tradeCatalog, wallet))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry harvestOre(HarvestOreConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.HARVEST_ORE)
                        .displayName("Harvest Ore")
                        .description("Mine ore blocks from a nearby vein")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.HARVEST_ORE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("iron_ore"))
                        .build())
                .factory(request -> new HarvestOreBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry excavateSubstrate(ExcavateSubstrateConfig config,
                                                  BehaviorSupport support,
                                                  ExcavateSubstrateYieldDataManager yieldData) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.EXCAVATE_SUBSTRATE)
                        .displayName("Excavate Substrate")
                        .description("Dig surface gravel and sand for materials")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.EXCAVATE_SUBSTRATE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("iron_shovel"))
                        .build())
                .factory(request -> new ExcavateSubstrateBehavior(config, support, yieldData))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry carveTuffie(CarveTuffieConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CARVE_TUFFIE)
                        .displayName("Carve Tuffie")
                        .description("Carve a stone Tuffie beside the workshop, one stage at a time")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CARVE_TUFFIE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("chiseled_tuff_bricks"))
                        .build())
                .factory(request -> new CarveTuffieBehavior(config, support))
                .build();
    }

    // Enchanting

    @Provides
    @IntoSet
    static BehaviorCatalogEntry enchantItem(EnchantItemConfig config,
                                            BehaviorSupport support,
                                            EnchantmentEngine enchantmentEngine) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.ENCHANT_ITEM)
                        .displayName("Enchant Item")
                        .description("Apply enchantments to an item at the enchanting table")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.HEAVY)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(40).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.ENCHANT_ITEM.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("enchanting_table"))
                        .build())
                .factory(request -> new EnchantItemBehavior(config, support, enchantmentEngine))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry bindVexes(BindVexesConfig config, BehaviorSupport support) {
        ClockTicks channel = BindVexesAnimations.CHANNEL_DURATION;
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.BIND_VEXES)
                        .displayName("Bind Vexes")
                        .description("Channel a spell that holds and weakens nearby vexes")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(channel.asGameTicks())
                        .maxRunDuration(ClockTicks.of(channel.getTicks() * 2))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.BIND_VEXES.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("enchanted_book"))
                        .build())
                .factory(request -> new BindVexesBehavior(config, support))
                .build();
    }

    // Idle / Leisure

    @Provides
    @IntoSet
    static BehaviorCatalogEntry walkDog(WalkDogConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.WALK_DOG)
                        .displayName("Walk Dog")
                        .description("Take a tamed wolf for a leisurely walk around the village")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .estimatedDuration(ClockTicks.seconds(60).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .maxRunDuration(ClockTicks.seconds(150))
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.WALK_DOG.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("lead"))
                        .build())
                .factory(request -> new WalkDogBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry petAnimal(PetAnimalConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.PET_ANIMAL)
                        .displayName("Pet Animal")
                        .description("Walk up to a nearby pettable animal and give it a pet")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(config.petCount()).asGameTicks())
                        .planUse(InvocationUse.SITUATIONAL)
                        .targetEligibilityTag(SettlementsEntityTypeTags.PETTABLE)
                        .maxRunDuration(PetAnimalBehavior.MAX_RUN_DURATION)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.PET_ANIMAL.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("bone"))
                        .build())
                .factory(request -> new PetAnimalBehavior(config, support, request.selectedTarget()))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry namePet(NamePetConfig config,
                                        BehaviorSupport support,
                                        PetNamePoolDataManager petNames) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.NAME_PET)
                        .displayName("Name Pet")
                        .description("Try out names on a nameless pet until it likes one, then give it a name tag")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(15).asGameTicks())
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.NAME_PET.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("name_tag"))
                        .build())
                .factory(request -> new NamePetBehavior(config, support, petNames, request.selectedTarget()))
                .build();
    }

    // Leatherworking

    @Provides
    @IntoSet
    static BehaviorCatalogEntry dyeLeather(DyeLeatherConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.DYE_LEATHER)
                        .displayName("Dye Leather")
                        .description("Dye leather armor on an armor stand")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.DYE_LEATHER.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("leather_chestplate"))
                        .build())
                .factory(request -> new DyeLeatherBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry washLeather(WashLeatherConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.WASH_LEATHER)
                        .displayName("Wash Leather")
                        .description("Wash leather in the cauldron")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(false)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.WASH_LEATHER.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("leather"))
                        .build())
                .factory(request -> new WashLeatherBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry cleanCauldron(CleanCauldronConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CLEAN_CAULDRON)
                        .displayName("Clean Cauldron")
                        .description("Scrub out the cauldron and leave it empty")
                        .category(BehaviorCategory.WORK)
                        .intensity(WorkIntensity.LIGHT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .estimatedDuration(ClockTicks.seconds(15).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CLEAN_CAULDRON.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("cauldron"))
                        .build())
                .factory(request -> new CleanCauldronBehavior(config, support))
                .build();
    }

    // Nitwit / Mischief

    @Provides
    @IntoSet
    static BehaviorCatalogEntry ringBell(RingBellConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.RING_BELL)
                        .displayName("Ring Bell")
                        .description("Ring a nearby village bell for no productive reason")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .requiredChannel(BehaviorChannel.COGNITION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.RING_BELL.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("bell"))
                        .build())
                .factory(request -> new RingBellBehavior(config, support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry throwEggs(BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.THROW_EGGS)
                        .displayName("Throw Eggs")
                        .description("Pelt nearby villagers, players, and wandering traders with eggs")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.THROW_EGGS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("egg"))
                        .build())
                .factory(request -> new ThrowEggsBehavior(support))
                .build();
    }

    @Provides
    @IntoSet
    static BehaviorCatalogEntry chaseChickens(ChaseChickensConfig config, BehaviorSupport support) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.CHASE_CHICKENS)
                        .displayName("Chase Chickens")
                        .description("Chase a chicken around the village")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(30).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.CHASE_CHICKENS.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("feather"))
                        .build())
                .factory(request -> new ChaseChickensBehavior(config, support))
                .build();
    }

    // Foraging

    @Provides
    @IntoSet
    static BehaviorCatalogEntry scavenge(ScavengeConfig config,
                                         BehaviorSupport support,
                                         ScavengeYieldDataManager yieldData) {
        return BehaviorCatalogEntry.builder()
                .descriptor(BehaviorPlanningMetadata.builder()
                        .key(BehaviorKey.SCAVENGE)
                        .displayName("Scavenge")
                        .description("Rummage ground foliage for a small trickle of miscellany")
                        .category(BehaviorCategory.LEISURE)
                        .intensity(WorkIntensity.NONE)
                        .requiredChannel(BehaviorChannel.MOVEMENT)
                        .requiredChannel(BehaviorChannel.INTERACTION)
                        .estimatedDuration(ClockTicks.seconds(20).asGameTicks())
                        .planUse(InvocationUse.AGENDA)
                        .interruptible(true)
                        .build())
                .displayInfo(BehaviorDisplayMetadata.builder()
                        .displayNameKey(BehaviorKey.SCAVENGE.displayNameKey())
                        .iconItemId(ResourceLocation.withDefaultNamespace("short_grass"))
                        .build())
                .factory(request -> new ScavengeBehavior(config, support, yieldData))
                .build();
    }

}
