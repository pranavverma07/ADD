package com.example.add1.server

import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Statement

/**
 * A small wrapper around one SQLite connection. Every call goes through [tx], which runs one
 * transaction at a time, so two people can never get the same slot or the last pack of a medicine.
 */
class Database(path: String) : AutoCloseable {
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$path")

    init {
        connection.createStatement().use { it.execute("PRAGMA foreign_keys = ON") }
        connection.autoCommit = false
        tx { SCHEMA.split(";").map(String::trim).filter(String::isNotEmpty).forEach { update(it) } }
    }

    @Synchronized
    fun <T> tx(block: Database.() -> T): T =
        try {
            block().also { connection.commit() }
        } catch (e: Throwable) {
            connection.rollback()
            throw e
        }

    /** Runs an INSERT and returns the new row's id. */
    fun insert(sql: String, vararg args: Any?): Int =
        connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { statement ->
            statement.bind(args)
            statement.executeUpdate()
            statement.generatedKeys.use { if (it.next()) it.getInt(1) else 0 }
        }

    /** Runs any other statement and returns how many rows it changed. */
    fun update(sql: String, vararg args: Any?): Int =
        connection.prepareStatement(sql).use { statement ->
            statement.bind(args)
            statement.executeUpdate()
        }

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> =
        connection.prepareStatement(sql).use { statement ->
            statement.bind(args)
            statement.executeQuery().use { rows ->
                buildList { while (rows.next()) add(map(rows)) }
            }
        }

    fun <T> one(sql: String, vararg args: Any?, map: (ResultSet) -> T): T? =
        query(sql, *args, map = map).firstOrNull()

    override fun close() = connection.close()

    private fun PreparedStatement.bind(args: Array<out Any?>) =
        args.forEachIndexed { index, value -> setObject(index + 1, value) }
}

fun ResultSet.intOrNull(column: String): Int? = getInt(column).takeUnless { wasNull() }

private const val SCHEMA = """
CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT NOT NULL);

CREATE TABLE IF NOT EXISTS patients (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    phone TEXT NOT NULL UNIQUE,
    password TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS doctors (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    registration TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL,
    specialization TEXT NOT NULL,
    password TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS sessions (
    token_hash TEXT PRIMARY KEY,
    role TEXT NOT NULL,
    user_id INTEGER NOT NULL,
    expires_at TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS medicines (
    id INTEGER PRIMARY KEY,
    name TEXT NOT NULL,
    strength TEXT NOT NULL,
    category TEXT NOT NULL,
    uses TEXT NOT NULL,
    ingredients TEXT NOT NULL,
    unit TEXT NOT NULL,
    units_per_pack INTEGER NOT NULL,
    price INTEGER NOT NULL,
    prescription_only INTEGER NOT NULL,
    max_packs INTEGER NOT NULL,
    stock INTEGER NOT NULL CHECK (stock >= 0)
);

CREATE TABLE IF NOT EXISTS appointments (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    patient_id INTEGER NOT NULL REFERENCES patients(id),
    doctor_id INTEGER NOT NULL REFERENCES doctors(id),
    start TEXT NOT NULL,
    reason TEXT NOT NULL,
    status TEXT NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS one_patient_per_slot
    ON appointments(doctor_id, start) WHERE status <> 'CANCELLED';

CREATE TABLE IF NOT EXISTS prescriptions (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    doctor_id INTEGER NOT NULL REFERENCES doctors(id),
    patient_id INTEGER NOT NULL REFERENCES patients(id),
    appointment_id INTEGER UNIQUE REFERENCES appointments(id),
    diagnosis TEXT NOT NULL,
    advice TEXT NOT NULL,
    issued_at TEXT NOT NULL,
    valid_until TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS prescription_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    prescription_id INTEGER NOT NULL REFERENCES prescriptions(id),
    medicine_id INTEGER NOT NULL REFERENCES medicines(id),
    morning INTEGER NOT NULL,
    afternoon INTEGER NOT NULL,
    night INTEGER NOT NULL,
    days INTEGER NOT NULL,
    food TEXT NOT NULL,
    packs INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS orders (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    patient_id INTEGER NOT NULL REFERENCES patients(id),
    prescription_id INTEGER REFERENCES prescriptions(id),
    request_id TEXT NOT NULL,
    status TEXT NOT NULL,
    pickup_code TEXT NOT NULL UNIQUE,
    payment TEXT NOT NULL,
    created_at TEXT NOT NULL,
    collected_at TEXT,
    UNIQUE (patient_id, request_id)
);
CREATE UNIQUE INDEX IF NOT EXISTS one_order_per_prescription
    ON orders(prescription_id) WHERE status <> 'CANCELLED';

CREATE TABLE IF NOT EXISTS order_items (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    order_id INTEGER NOT NULL REFERENCES orders(id),
    medicine_id INTEGER NOT NULL REFERENCES medicines(id),
    packs INTEGER NOT NULL,
    price INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS notifications (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    role TEXT NOT NULL,
    user_id INTEGER NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    link TEXT NOT NULL,
    created_at TEXT NOT NULL,
    is_read INTEGER NOT NULL DEFAULT 0
)
"""
