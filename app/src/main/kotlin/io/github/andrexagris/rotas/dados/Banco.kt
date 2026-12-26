package io.github.andrexagris.rotas.dados

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** Cidade preparada: o arquivo com o mapa fica em filesDir/cidades/<arquivo>. */
@Entity(tableName = "cidade")
data class CidadeSalva(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    /** "Santa Catarina" ou "Área escolhida" */
    val descricao: String,
    /** Relação do município no OpenStreetMap (0 se for área desenhada). */
    val relacao: Long,
    val sul: Double, val oeste: Double, val norte: Double, val leste: Double,
    /** true = só o retângulo escolhido no mapa */
    val porArea: Boolean,
    val centroLat: Double, val centroLon: Double,
    val arquivo: String,
    val bytes: Long,
    val preparadaEm: Long,
)

@Entity(tableName = "lugar")
data class Lugar(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val lat: Double,
    val lon: Double,
    val endereco: String,
)

/** Partida (ordem = -1) e paradas da lista atual. */
@Entity(tableName = "parada")
data class Parada(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val ordem: Int,
    val nome: String,
    val lat: Double,
    val lon: Double,
    val endereco: String,
    val pessoas: Int = 1,
    /** 0 = livre; c = travada no carro c */
    val trava: Int = 0,
    /** true = o carro que tiver esta parada termina nela */
    @ColumnInfo(defaultValue = "0") val ultima: Boolean = false,
    /** 0 = livre; k = travada como a k-ésima parada do carro em que estiver */
    @ColumnInfo(defaultValue = "0") val posicao: Int = 0,
) {
    val partida get() = ordem < 0
    /** Nome para mostrar: o nome dado, ou o endereço. */
    val titulo get() = nome.ifBlank { endereco }
}

/** Um conjunto de paradas guardado para usar de novo. */
@Entity(tableName = "grupo")
data class Grupo(@PrimaryKey(autoGenerate = true) val id: Long = 0, val nome: String)

@Entity(tableName = "parada_grupo")
data class ParadaGrupo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val grupoId: Long,
    val ordem: Int,
    val nome: String,
    val lat: Double,
    val lon: Double,
    val endereco: String,
    val pessoas: Int = 1,
) {
    val titulo get() = nome.ifBlank { endereco }
}

/** O grupo com as paradas dele. */
data class GrupoSalvo(@Embedded val grupo: Grupo, @Relation(parentColumn = "id", entityColumn = "grupoId") val soltas: List<ParadaGrupo>) {
    val nome get() = grupo.nome
    val paradas get() = soltas.sortedBy { it.ordem }
    val pessoas get() = soltas.sumOf { it.pessoas }

    /** As mesmas paradas, sem olhar os números do banco. */
    fun mesmoConteudo(o: GrupoSalvo) = nome == o.nome && paradas.map { it.copy(id = 0, grupoId = 0) } == o.paradas.map { it.copy(id = 0, grupoId = 0) }
}

@Dao
interface GrupoDao {
    @Transaction @Query("SELECT * FROM grupo ORDER BY nome COLLATE NOCASE") fun todos(): Flow<List<GrupoSalvo>>
    @Transaction @Query("SELECT * FROM grupo ORDER BY nome COLLATE NOCASE") suspend fun lista(): List<GrupoSalvo>
    @Insert suspend fun inserirGrupo(g: Grupo): Long
    @Insert suspend fun inserirParadas(p: List<ParadaGrupo>)
    @Update suspend fun atualizar(g: Grupo)
    @Query("DELETE FROM grupo WHERE id = :id") suspend fun apagarGrupo(id: Long)
    @Query("DELETE FROM parada_grupo WHERE grupoId = :id") suspend fun apagarParadas(id: Long)

    /** Grava um grupo novo; com [substituir], troca as paradas de um que já existe. */
    @Transaction
    suspend fun gravar(nome: String, paradas: List<ParadaGrupo>, substituir: Long? = null) {
        if (substituir != null) { atualizar(Grupo(substituir, nome)); apagarParadas(substituir) }
        val id = substituir ?: inserirGrupo(Grupo(nome = nome))
        inserirParadas(paradas.mapIndexed { i, p -> p.copy(id = 0, grupoId = id, ordem = i) })
    }

    @Transaction
    suspend fun apagar(id: Long) { apagarParadas(id); apagarGrupo(id) }
}

@Dao
interface CidadeDao {
    @Query("SELECT * FROM cidade ORDER BY nome") fun todas(): Flow<List<CidadeSalva>>
    @Query("SELECT * FROM cidade") suspend fun lista(): List<CidadeSalva>
    @Query("SELECT * FROM cidade WHERE id = :id") suspend fun porId(id: Long): CidadeSalva?
    @Insert suspend fun inserir(c: CidadeSalva): Long
    @Update suspend fun atualizar(c: CidadeSalva)
    @Delete suspend fun apagar(c: CidadeSalva)
}

@Dao
interface LugarDao {
    @Query("SELECT * FROM lugar ORDER BY nome COLLATE NOCASE") fun todos(): Flow<List<Lugar>>
    @Query("SELECT * FROM lugar") suspend fun lista(): List<Lugar>
    @Insert suspend fun inserir(l: Lugar): Long
    @Insert suspend fun inserirVarios(l: List<Lugar>)
    @Update suspend fun atualizar(l: Lugar)
    @Delete suspend fun apagar(l: Lugar)
    @Query("DELETE FROM lugar") suspend fun apagarTodos()
}

@Dao
interface ParadaDao {
    @Query("SELECT * FROM parada ORDER BY ordem") fun todas(): Flow<List<Parada>>
    @Query("SELECT * FROM parada ORDER BY ordem") suspend fun lista(): List<Parada>
    @Insert suspend fun inserir(p: Parada): Long
    @Insert suspend fun inserirVarias(p: List<Parada>)
    @Update suspend fun atualizar(p: Parada)
    @Update suspend fun atualizarVarias(p: List<Parada>)
    @Delete suspend fun apagar(p: Parada)
    @Query("DELETE FROM parada WHERE ordem >= 0") suspend fun limparParadas()
    @Query("DELETE FROM parada") suspend fun limparTudo()
    @Query("SELECT COALESCE(MAX(ordem), -1) FROM parada") suspend fun maiorOrdem(): Int

    @Transaction
    suspend fun substituir(lista: List<Parada>) { limparTudo(); lista.forEach { inserir(it) } }
}

@Database(entities = [CidadeSalva::class, Lugar::class, Parada::class, Grupo::class, ParadaGrupo::class], version = 3, exportSchema = false)
abstract class Banco : RoomDatabase() {
    abstract fun cidades(): CidadeDao
    abstract fun lugares(): LugarDao
    abstract fun paradas(): ParadaDao
    abstract fun grupos(): GrupoDao

    companion object {
        /** Versão 2: trava como última parada. */
        val DE_1_PARA_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parada ADD COLUMN ultima INTEGER NOT NULL DEFAULT 0")
            }
        }

        /** Versão 3: trava de posição e grupos salvos. */
        val DE_2_PARA_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE parada ADD COLUMN posicao INTEGER NOT NULL DEFAULT 0")
                db.execSQL("CREATE TABLE IF NOT EXISTS `grupo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `nome` TEXT NOT NULL)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `parada_grupo` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `grupoId` INTEGER NOT NULL, `ordem` INTEGER NOT NULL, " +
                        "`nome` TEXT NOT NULL, `lat` REAL NOT NULL, `lon` REAL NOT NULL, `endereco` TEXT NOT NULL, `pessoas` INTEGER NOT NULL)",
                )
            }
        }

        @Volatile private var instancia: Banco? = null
        fun de(contexto: Context): Banco = instancia ?: synchronized(this) {
            instancia ?: Room.databaseBuilder(contexto.applicationContext, Banco::class.java, "rotas.db")
                .addMigrations(DE_1_PARA_2, DE_2_PARA_3).build().also { instancia = it }
        }
    }
}
