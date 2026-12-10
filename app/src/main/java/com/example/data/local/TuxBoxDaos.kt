package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DistroDao {
    @Query("SELECT * FROM distro_instances ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DistroInstanceEntity>>

    @Query("SELECT * FROM distro_instances WHERE id = :id")
    fun observeById(id: String): Flow<DistroInstanceEntity?>

    @Query("SELECT * FROM distro_instances WHERE id = :id")
    suspend fun getById(id: String): DistroInstanceEntity?

    @Query("SELECT COUNT(*) FROM distro_instances")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(instance: DistroInstanceEntity)

    @Update
    suspend fun update(instance: DistroInstanceEntity)

    @Query("UPDATE distro_instances SET status = :status, lastStartedAt = :startedAt, bootCount = bootCount + :incrementBoot WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, startedAt: Long, incrementBoot: Int)

    @Query("DELETE FROM distro_instances WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface PackageDao {
    @Query("SELECT * FROM installed_packages WHERE distroId = :distroId ORDER BY packageName ASC")
    fun observeForDistro(distroId: String): Flow<List<InstalledPackageEntity>>

    @Query("SELECT * FROM installed_packages WHERE distroId = :distroId ORDER BY packageName ASC")
    suspend fun getForDistro(distroId: String): List<InstalledPackageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(packages: List<InstalledPackageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(pkg: InstalledPackageEntity)

    @Query("DELETE FROM installed_packages WHERE distroId = :distroId AND packageName = :packageName")
    suspend fun delete(distroId: String, packageName: String)

    @Query("DELETE FROM installed_packages WHERE distroId = :distroId")
    suspend fun deleteAllForDistro(distroId: String)
}

@Dao
interface HistoryDao {
    @Query("SELECT * FROM command_history WHERE distroId = :distroId ORDER BY executedAt DESC LIMIT 100")
    fun observeForDistro(distroId: String): Flow<List<CommandHistoryEntity>>

    @Query("SELECT * FROM command_history WHERE distroId = :distroId ORDER BY executedAt ASC LIMIT 100")
    suspend fun getForDistro(distroId: String): List<CommandHistoryEntity>

    @Insert
    suspend fun insert(entry: CommandHistoryEntity)

    @Query("DELETE FROM command_history WHERE distroId = :distroId")
    suspend fun clearForDistro(distroId: String)
}
