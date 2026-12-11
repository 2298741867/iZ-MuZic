package com.izmuzic.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.TypeConverter
import androidx.room.Update
import com.izmuzic.app.data.model.CovenantStatus
import com.izmuzic.app.data.model.FederatedCovenantEntity
import com.izmuzic.app.data.model.LedgerEventEntity
import com.izmuzic.app.data.model.LedgerEventType
import com.izmuzic.app.data.model.OperatorStateEntity
import com.izmuzic.app.data.model.RedemptionRecordEntity
import com.izmuzic.app.data.model.RedemptionStatus
import com.izmuzic.app.data.model.RewardCatalogEntity
import com.izmuzic.app.data.model.RewardCategory
import com.izmuzic.app.data.model.WarpTransferEntity
import kotlinx.coroutines.flow.Flow

class ProtocolTypeConverters {
    @TypeConverter
    fun fromRewardCategory(value: RewardCategory): String = value.name

    @TypeConverter
    fun toRewardCategory(value: String): RewardCategory = RewardCategory.valueOf(value)

    @TypeConverter
    fun fromCovenantStatus(value: CovenantStatus): String = value.name

    @TypeConverter
    fun toCovenantStatus(value: String): CovenantStatus = CovenantStatus.valueOf(value)

    @TypeConverter
    fun fromLedgerEventType(value: LedgerEventType): String = value.name

    @TypeConverter
    fun toLedgerEventType(value: String): LedgerEventType = LedgerEventType.valueOf(value)

    @TypeConverter
    fun fromRedemptionStatus(value: RedemptionStatus): String = value.name

    @TypeConverter
    fun toRedemptionStatus(value: String): RedemptionStatus = RedemptionStatus.valueOf(value)
}

@Dao
interface ProtocolDao {

    @Query("SELECT * FROM operator_state WHERE id = 1")
    fun observeOperatorState(): Flow<OperatorStateEntity?>

    @Query("SELECT * FROM operator_state WHERE id = 1")
    suspend fun getOperatorState(): OperatorStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOperatorState(state: OperatorStateEntity)

    @Query("SELECT * FROM federated_covenants ORDER BY unclaimedReward DESC, modelName ASC")
    fun observeCovenants(): Flow<List<FederatedCovenantEntity>>

    @Query("SELECT * FROM federated_covenants")
    suspend fun getCovenants(): List<FederatedCovenantEntity>

    @Query("SELECT * FROM federated_covenants WHERE id = :id")
    suspend fun getCovenantById(id: String): FederatedCovenantEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCovenants(items: List<FederatedCovenantEntity>)

    @Update
    suspend fun updateCovenant(covenant: FederatedCovenantEntity)

    @Query("SELECT * FROM reward_catalog ORDER BY costPoints ASC")
    fun observeRewardCatalog(): Flow<List<RewardCatalogEntity>>

    @Query("SELECT * FROM reward_catalog WHERE id = :id")
    suspend fun getRewardById(id: String): RewardCatalogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRewards(items: List<RewardCatalogEntity>)

    @Update
    suspend fun updateReward(item: RewardCatalogEntity)

    @Query("SELECT * FROM redemption_records ORDER BY timestamp DESC")
    fun observeRedemptionRecords(): Flow<List<RedemptionRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRedemptionRecord(record: RedemptionRecordEntity)

    @Query("SELECT * FROM ledger_events ORDER BY timestamp DESC LIMIT 120")
    fun observeLedgerEvents(): Flow<List<LedgerEventEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEvent(event: LedgerEventEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLedgerEvents(events: List<LedgerEventEntity>)

    @Transaction
    suspend fun executeRedemptionTransaction(
        updatedOperator: OperatorStateEntity,
        updatedReward: RewardCatalogEntity,
        redemptionRecord: RedemptionRecordEntity,
        ledgerEvent: LedgerEventEntity
    ) {
        upsertOperatorState(updatedOperator)
        updateReward(updatedReward)
        insertRedemptionRecord(redemptionRecord)
        insertLedgerEvent(ledgerEvent)
    }

    @Transaction
    suspend fun executeCovenantUpdateTransaction(
        updatedOperator: OperatorStateEntity,
        updatedCovenants: List<FederatedCovenantEntity>,
        ledgerEvent: LedgerEventEntity
    ) {
        upsertOperatorState(updatedOperator)
        insertCovenants(updatedCovenants)
        insertLedgerEvent(ledgerEvent)
    }

    @Query("SELECT * FROM warp_transfers ORDER BY timestamp DESC LIMIT 50")
    fun observeWarpTransfers(): Flow<List<WarpTransferEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWarpTransfer(transfer: WarpTransferEntity)

    @Transaction
    suspend fun executeWarpTransferTransaction(
        updatedOperator: OperatorStateEntity,
        transfer: WarpTransferEntity,
        ledgerEvent: LedgerEventEntity
    ) {
        upsertOperatorState(updatedOperator)
        insertWarpTransfer(transfer)
        insertLedgerEvent(ledgerEvent)
    }
}
