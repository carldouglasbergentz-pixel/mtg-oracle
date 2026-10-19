package mtgoracle.data

import java.io.File
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The sync's long writes and the window's reads and writes, at the same time (SQLITE_BUSY, 2026-10-19). */
class WalTest {
    private fun count(db: MtgDb) = db.read { it.count("SELECT COUNT(*) FROM decks") }

    /** [block] while another connection holds a write transaction open, as the sync does for up to ~9 s. */
    private fun whileSyncWrites(db: MtgDb, block: () -> Unit) {
        val open = CountDownLatch(1)
        val done = CountDownLatch(1)
        val writer = thread {
            db.write { conn ->
                conn.createStatement().use { it.executeUpdate("INSERT INTO sync_state (source, updated_at, last_sync) VALUES ('wal-test', 'x', 'x')") }
                open.countDown()
                done.await()
            }
        }
        open.await()
        try { block() } finally { done.countDown(); writer.join() }
    }

    @Test
    fun `a migrated database is in WAL mode, and a read goes through while a write is open`() {
        val file = FixtureDb.copy()
        try {
            val db = MtgDb(file).also { it.migrate(backups = null) }
            assertEquals("wal", db.read { conn -> conn.createStatement().use { st -> st.executeQuery("PRAGMA journal_mode").use { it.next(); it.getString(1) } } })
            val before = count(db)
            whileSyncWrites(db) { assertEquals(before, count(MtgDb(file, writable = false))) }
            // Every connection closed, the -wal file is gone: a read-only open must still read (the tests' DbFixture.readOnly).
            assertEquals(false, File(file.path + "-wal").exists())
            assertEquals(before, count(MtgDb(file, writable = false)))
        } finally {
            file.parentFile.deleteRecursively()
        }
    }

    @Test
    fun `a write that waits out the sync is named for what it is, and changes nothing`() {
        val file = FixtureDb.copy()
        try {
            MtgDb(file).migrate(backups = null)
            val db = MtgDb(file)
            val impatient = MtgDb(file, writeWaitMillis = 200)
            val before = count(db)
            whileSyncWrites(db) {
                val e = assertFailsWith<DatabaseBusyException> { LibraryWriter(impatient).createDeck("wal test", folderId = null) }
                assertEquals(true, "sync" in e.message.orEmpty())
            }
            assertEquals(before, count(db))
        } finally {
            file.parentFile.deleteRecursively()
        }
    }

    @Test
    fun `a copy holds what the WAL holds`() {
        val file = FixtureDb.copy()
        val target = File(file.parentFile, "copy/mtg.db")
        try {
            val db = MtgDb(file).also { it.migrate(backups = null) }
            db.write { conn -> conn.createStatement().use { it.executeUpdate("INSERT INTO sync_state (source, updated_at, last_sync) VALUES ('wal-copy', 'x', 'x')") } }
            // A reader kept open keeps SQLite from checkpointing on close, so the row stays in the -wal file.
            db.read { _ ->
                db.copyTo(target)
                assertEquals(1, MtgDb(target, writable = false).read { it.count("SELECT COUNT(*) FROM sync_state WHERE source = 'wal-copy'") })
            }
        } finally {
            file.parentFile.deleteRecursively()
        }
    }
}
