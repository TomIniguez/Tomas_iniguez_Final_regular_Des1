package ar.edu.dai.robotmonitor.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "robots")
data class RobotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sector: String,
    val battery: Int,
    val status: String,
    val updatedAt: Long
)

/** Marca de que hay guardada una flota completa válida (fila única, id = 1). */
@Entity(tableName = "sincronizacion")
data class SincronizacionEntity(
    @PrimaryKey val id: Int = 1,
    val momento: Long
)

@Dao
abstract class RobotDao {
    @Query("SELECT * FROM robots ORDER BY id")
    abstract fun observarTodos(): Flow<List<RobotEntity>>

    @Query("SELECT * FROM sincronizacion WHERE id = 1")
    abstract fun observarSincronizacion(): Flow<SincronizacionEntity?>

    @Query("DELETE FROM robots")
    abstract suspend fun eliminarTodos()

    @Insert(onConflict = OnConflictStrategy.ABORT)
    abstract suspend fun insertarTodos(robots: List<RobotEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun registrarSincronizacion(marca: SincronizacionEntity)

    /** Reemplazo atómico: o se aplica la flota completa con su marca, o no cambia nada. */
    @Transaction
    open suspend fun reemplazarFlota(robots: List<RobotEntity>, momento: Long) {
        eliminarTodos()
        insertarTodos(robots)
        registrarSincronizacion(SincronizacionEntity(momento = momento))
    }
}

@Database(entities = [RobotEntity::class, SincronizacionEntity::class], version = 2, exportSchema = false)
abstract class RobotDatabase : RoomDatabase() {
    abstract fun robotDao(): RobotDao

    companion object {
        val MIGRACION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS sincronizacion " +
                        "(id INTEGER NOT NULL, momento INTEGER NOT NULL, PRIMARY KEY(id))"
                )
                // Si la versión 1 ya tenía robots, se los considera la última flota válida.
                db.execSQL(
                    "INSERT OR REPLACE INTO sincronizacion (id, momento) " +
                        "SELECT 1, MAX(updatedAt) FROM robots HAVING COUNT(*) > 0"
                )
            }
        }

        @Volatile private var instance: RobotDatabase? = null
        fun get(context: Context): RobotDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext,
                RobotDatabase::class.java, "robots.db")
                .addMigrations(MIGRACION_1_2)
                .build().also { instance = it }
        }
    }
}
