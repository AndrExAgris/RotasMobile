package io.github.andrexagris.rotas

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import io.github.andrexagris.rotas.dados.Banco
import io.github.andrexagris.rotas.dados.ParadaGrupo
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** O banco das versões antigas abre na de agora com tudo no lugar (o Room confere as colunas ao abrir). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class MigracaoTest {
    private fun migrar(de: Int) {
        val app = RuntimeEnvironment.getApplication(); val nome = "antigo$de.db"
        val arquivo = app.getDatabasePath(nome).apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(arquivo, null).use { db ->
            db.execSQL("CREATE TABLE cidade (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nome TEXT NOT NULL, descricao TEXT NOT NULL, relacao INTEGER NOT NULL, sul REAL NOT NULL, oeste REAL NOT NULL, norte REAL NOT NULL, leste REAL NOT NULL, porArea INTEGER NOT NULL, centroLat REAL NOT NULL, centroLon REAL NOT NULL, arquivo TEXT NOT NULL, bytes INTEGER NOT NULL, preparadaEm INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE lugar (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, nome TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, endereco TEXT NOT NULL)")
            db.execSQL("CREATE TABLE parada (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, ordem INTEGER NOT NULL, nome TEXT NOT NULL, lat REAL NOT NULL, lon REAL NOT NULL, endereco TEXT NOT NULL, pessoas INTEGER NOT NULL, trava INTEGER NOT NULL" + (if (de >= 2) ", ultima INTEGER NOT NULL DEFAULT 0" else "") + ")")
            db.execSQL("INSERT INTO cidade VALUES (1,'Joinville','Santa Catarina',296650,-26.4,-49.0,-26.2,-48.8,0,-26.3,-48.85,'cidade-1.rotas',123,456)")
            db.execSQL("INSERT INTO lugar VALUES (1,'Casa',-26.3,-48.8,'Rua A, 1')")
            db.execSQL("INSERT INTO parada VALUES (5,-1,'UDESC',-26.2,-48.9,'Rua B, 2',1,0${if (de >= 2) ",0" else ""})")
            db.execSQL("INSERT INTO parada VALUES (6,0,'Ana',-26.3,-48.8,'Rua A, 1',2,1${if (de >= 2) ",1" else ""})")
            db.version = de
        }
        val b = Room.databaseBuilder(app, Banco::class.java, nome).addMigrations(Banco.DE_1_PARA_2, Banco.DE_2_PARA_3).build()
        runBlocking {
            assertEquals("cidade-1.rotas", b.cidades().lista().single().arquivo)
            assertEquals("Casa", b.lugares().lista().single().nome)
            val (partida, ana) = b.paradas().lista()
            assertTrue(partida.partida)
            assertEquals(listOf(6L, 2, 1, de >= 2, 0), listOf(ana.id, ana.pessoas, ana.trava, ana.ultima, ana.posicao))
            assertTrue(b.grupos().lista().isEmpty())
            b.grupos().gravar("Amigos", listOf(ParadaGrupo(grupoId = 0, ordem = 0, nome = "Ana", lat = -26.3, lon = -48.8, endereco = "Rua A, 1", pessoas = 2)))
            assertEquals(2, b.grupos().lista().single().pessoas)
        }
        b.close()
    }

    @Test fun daVersao1() = migrar(1)
    @Test fun daVersao2() = migrar(2)
}
