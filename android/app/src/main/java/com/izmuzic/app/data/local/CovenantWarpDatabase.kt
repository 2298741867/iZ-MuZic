package com.izmuzic.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.izmuzic.app.data.model.CovenantStatus
import com.izmuzic.app.data.model.FederatedCovenantEntity
import com.izmuzic.app.data.model.LedgerEventEntity
import com.izmuzic.app.data.model.LedgerEventType
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.RedemptionRecordEntity
import com.izmuzic.app.data.model.RewardCatalogEntity
import com.izmuzic.app.data.model.RewardCategory
import com.izmuzic.app.data.model.WarpTransferEntity

@Database(
    entities = [
        OperatorStateEntity::class,
        FederatedCovenantEntity::class,
        RewardCatalogEntity::class,
        RedemptionRecordEntity::class,
        LedgerEventEntity::class,
        WarpTransferEntity::class
    ],
    version = 4,
    exportSchema = false
)
@TypeConverters(ProtocolTypeConverters::class)
abstract class CovenantWarpDatabase : RoomDatabase() {
    abstract fun protocolDao(): ProtocolDao

    companion object {
        @Volatile
        private var INSTANCE: CovenantWarpDatabase? = null

        fun getInstance(context: Context): CovenantWarpDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CovenantWarpDatabase::class.java,
                    "covenant_warp_protocol.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build().also { INSTANCE = it }
            }
        }

        suspend fun seedIfEmpty(dao: ProtocolDao) {
            if (dao.getOperatorState() != null) return

            val now = System.currentTimeMillis()
            dao.upsertOperatorState(OperatorStateEntity())

            dao.insertCovenants(
                listOf(
                    FederatedCovenantEntity(
                        id = "cov_vit_edge",
                        modelName = "Vision Transformer Edge-V4",
                        covenantUri = "federated-ai-rewards-covenant.ai.studio/vit-v4",
                        framework = "PyTorch FedAvg",
                        status = CovenantStatus.ACTIVE,
                        epochCurrent = 14,
                        epochTotal = 20,
                        gradientCount = 184,
                        validationAccuracy = 96.4,
                        unclaimedReward = 480,
                        rewardPerGradient = 65,
                        verificationHash = "0x9f3a81e2c409b71d"
                    ),
                    FederatedCovenantEntity(
                        id = "cov_biomed_llm",
                        modelName = "BioMed Federated LLM-7B",
                        covenantUri = "federated-ai-rewards-covenant.ai.studio/biomed",
                        framework = "JAX-Fed DP-SGD",
                        status = CovenantStatus.ACTIVE,
                        epochCurrent = 9,
                        epochTotal = 16,
                        gradientCount = 112,
                        validationAccuracy = 93.8,
                        unclaimedReward = 620,
                        rewardPerGradient = 95,
                        verificationHash = "0x4c17d9a0e582f3a1"
                    ),
                    FederatedCovenantEntity(
                        id = "cov_speech_shard",
                        modelName = "Privacy Speech Shard-ZK",
                        covenantUri = "federated-ai-rewards-covenant.ai.studio/speech",
                        framework = "TF Federated",
                        status = CovenantStatus.SYNCING,
                        epochCurrent = 6,
                        epochTotal = 12,
                        gradientCount = 76,
                        validationAccuracy = 91.2,
                        unclaimedReward = 290,
                        rewardPerGradient = 50,
                        verificationHash = "0x7b2e04f18c63a910"
                    ),
                    FederatedCovenantEntity(
                        id = "cov_warp_oracle",
                        modelName = "WARP+ Routing Latency Oracle",
                        covenantUri = "warp.plus/nQB8n/routing-oracle",
                        framework = "ONNX Edge-Mesh",
                        status = CovenantStatus.VERIFIED,
                        epochCurrent = 18,
                        epochTotal = 20,
                        gradientCount = 46,
                        validationAccuracy = 98.7,
                        unclaimedReward = 350,
                        rewardPerGradient = 80,
                        verificationHash = "0x2d8b61a904f7c312"
                    )
                )
            )

            dao.insertRewards(
                listOf(
                    RewardCatalogEntity(
                        id = "rew_warp_1gb",
                        title = "+1 GB WARP+ Quota",
                        description = "Instant encrypted tunnel bandwidth injection routed through warp.plus/nQB8n edge relays.",
                        costPoints = 450,
                        category = RewardCategory.BANDWIDTH,
                        badgeText = "INSTANT",
                        perkSummary = "+1.0 GB High-Speed Relay Quota",
                        dataQuotaBonusGb = 1.0
                    ),
                    RewardCatalogEntity(
                        id = "rew_warp_5gb",
                        title = "+5 GB WARP+ Turbo Pack",
                        description = "High-throughput priority allocation with zero-throttle WireGuard packet framing.",
                        costPoints = 1600,
                        category = RewardCategory.BANDWIDTH,
                        badgeText = "POPULAR",
                        perkSummary = "+5.0 GB WARP+ Priority Quota",
                        dataQuotaBonusGb = 5.0
                    ),
                    RewardCatalogEntity(
                        id = "rew_warp_25gb",
                        title = "+25 GB Sovereign Relay",
                        description = "Dedicated multi-region WARP+ bandwidth reservoir for continuous federated shard sync.",
                        costPoints = 6200,
                        category = RewardCategory.BANDWIDTH,
                        badgeText = "ELITE",
                        perkSummary = "+25.0 GB Sovereign Quota",
                        dataQuotaBonusGb = 25.0
                    ),
                    RewardCatalogEntity(
                        id = "rew_boost_15",
                        title = "+15% Covenant Yield Boost",
                        description = "Amplifies federated AI gradient verification rewards across all active covenant models.",
                        costPoints = 1200,
                        category = RewardCategory.BOOST,
                        badgeText = "7-DAY PASS",
                        perkSummary = "+15% Gradient Reward Multiplier",
                        yieldMultiplierBonus = 0.15,
                        multiplierBadge = "+15% Boost"
                    ),
                    RewardCatalogEntity(
                        id = "rew_boost_30",
                        title = "+30% Hyper-Node Multiplier",
                        description = "Maximum protocol yield multiplier for high-uptime operators verifying edge LLM epochs.",
                        costPoints = 2800,
                        category = RewardCategory.BOOST,
                        badgeText = "PRO NODE",
                        perkSummary = "+30% Covenant Yield Multiplier",
                        yieldMultiplierBonus = 0.30,
                        multiplierBadge = "+30% Hyper"
                    ),
                    RewardCatalogEntity(
                        id = "rew_zk_3hop",
                        title = "ZK 3-Hop Onion Pass",
                        description = "Upgrades active tunnel cipher to ChaCha20-Poly1305 multi-hop zero-knowledge routing.",
                        costPoints = 2100,
                        category = RewardCategory.SECURITY,
                        badgeText = "ZK-PROOF",
                        perkSummary = "3-Hop ChaCha20-Poly1305 Cipher",
                        zkTierUpgrade = "3-Hop ZK · ChaCha20-Poly1305"
                    ),
                    RewardCatalogEntity(
                        id = "rew_audit_key",
                        title = "Gradient Audit Verifier Key",
                        description = "Cryptographic attestation credential authorizing peer gradient integrity checks.",
                        costPoints = 3400,
                        category = RewardCategory.SECURITY,
                        badgeText = "ATTESTED",
                        perkSummary = "Ed25519 Gradient Audit Key",
                        zkTierUpgrade = "Ed25519 ZK-Attested Mesh"
                    ),
                    RewardCatalogEntity(
                        id = "rew_gov_weight",
                        title = "Covenant Governance Seat",
                        description = "Increases protocol voting weight on reward curves and WARP+ relay quorum thresholds.",
                        costPoints = 4800,
                        category = RewardCategory.PROTOCOL,
                        badgeText = "QUORUM +1",
                        perkSummary = "+1 Protocol Quorum Vote Weight",
                        governanceWeightBonus = 1
                    )
                )
            )

            dao.insertLedgerEvents(
                listOf(
                    LedgerEventEntity(
                        id = "evt_seed_1",
                        title = "WARP+ Tunnel Handshake",
                        detail = "Encrypted relay established via warp.plus/nQB8n · 18ms",
                        eventType = LedgerEventType.TRANSIT_PROOF,
                        pointsDelta = 120,
                        timestamp = now - 180_000L,
                        proofHash = "0x8a41f02b9c7e13d5a01248f7b3e96c11"
                    ),
                    LedgerEventEntity(
                        id = "evt_seed_2",
                        title = "BioMed Federated LLM-7B",
                        detail = "Epoch 9 differential-privacy gradient batch verified",
                        eventType = LedgerEventType.GRADIENT_PROOF,
                        pointsDelta = 190,
                        timestamp = now - 640_000L,
                        proofHash = "0x4c17d9a0e582f3a17284b019f4e2d83a"
                    ),
                    LedgerEventEntity(
                        id = "evt_seed_3",
                        title = "Vision Transformer Edge-V4",
                        detail = "Covenant epoch payout settled to NODE #8821-COV",
                        eventType = LedgerEventType.COVENANT_CLAIM,
                        pointsDelta = 540,
                        timestamp = now - 1_450_000L,
                        proofHash = "0x9f3a81e2c409b71d55a0192b8c3f44e8"
                    )
                )
            )
        }
    }
}
