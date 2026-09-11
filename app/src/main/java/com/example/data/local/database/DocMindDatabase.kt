package com.example.data.local.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.CategoryDao
import com.example.data.local.dao.ChatDao
import com.example.data.local.dao.DocumentDao
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ChatMessageEntity
import com.example.data.local.entity.ChatSessionEntity
import com.example.data.local.entity.DocumentChunkEntity
import com.example.data.local.entity.DocumentEntity
import com.example.data.local.entity.DocumentTagEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        CategoryEntity::class,
        DocumentEntity::class,
        DocumentChunkEntity::class,
        DocumentTagEntity::class,
        ChatSessionEntity::class,
        ChatMessageEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class DocMindDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun categoryDao(): CategoryDao
    abstract fun chatDao(): ChatDao

    companion object {
        @Volatile
        private var INSTANCE: DocMindDatabase? = null

        fun getInstance(context: Context): DocMindDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    DocMindDatabase::class.java,
                    "docmind_vault.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(DatabaseCallback(context.applicationContext))
                    .build()
                INSTANCE = instance
                instance
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE categories ADD COLUMN normalizedName TEXT NOT NULL DEFAULT ''")
                db.execSQL("UPDATE categories SET normalizedName = lower(trim(name))")
                db.execSQL(
                    """
                    UPDATE documents
                    SET categoryId = (
                        SELECT MIN(kept.id)
                        FROM categories kept
                        WHERE kept.normalizedName = (
                            SELECT current.normalizedName
                            FROM categories current
                            WHERE current.id = documents.categoryId
                        )
                    )
                    WHERE categoryId IN (
                        SELECT duplicate.id
                        FROM categories duplicate
                        WHERE duplicate.id NOT IN (
                            SELECT MIN(id)
                            FROM categories
                            GROUP BY normalizedName
                        )
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    DELETE FROM categories
                    WHERE id NOT IN (
                        SELECT MIN(id)
                        FROM categories
                        GROUP BY normalizedName
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_categories_normalizedName` ON `categories` (`normalizedName`)"
                )
            }
        }
    }

    private class DatabaseCallback(
        private val context: Context
    ) : RoomDatabase.Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            super.onCreate(db)
            CoroutineScope(Dispatchers.IO).launch {
                val database = getInstance(context)
                populateInitialData(database)
            }
        }

        private suspend fun populateInitialData(database: DocMindDatabase) {
            val catDao = database.categoryDao()
            val docDao = database.documentDao()

            // 1. Prepopulate default categories
            val defaultCategories = listOf(
                CategoryEntity(id = 1, name = "Education", iconName = "school", colorHex = "#1B6EF3"),
                CategoryEntity(id = 2, name = "Career", iconName = "work", colorHex = "#0288D1"),
                CategoryEntity(id = 3, name = "Finance", iconName = "account_balance_wallet", colorHex = "#2E7D32"),
                CategoryEntity(id = 4, name = "Certificates", iconName = "verified", colorHex = "#F57C00"),
                CategoryEntity(id = 5, name = "Bills", iconName = "receipt_long", colorHex = "#C2185B"),
                CategoryEntity(id = 6, name = "Personal", iconName = "person", colorHex = "#7B1FA2"),
                CategoryEntity(id = 7, name = "Projects", iconName = "terminal", colorHex = "#00796B"),
                CategoryEntity(id = 8, name = "Other", iconName = "folder", colorHex = "#616161")
            )
            for (cat in defaultCategories) {
                catDao.insertCategory(cat)
            }

            // 2. Prepopulate realistic sample documents with extracted text, tags, and chunks
            val now = System.currentTimeMillis()
            val dayMs = 86400000L

            val sampleDocs = listOf(
                DocumentEntity(
                    id = 1,
                    name = "Resume_SoftwareEngineer.pdf",
                    mimeType = "application/pdf",
                    fileUri = "asset://mock/resume.pdf",
                    categoryId = 2, // Career
                    createdAt = now - (30 * dayMs),
                    modifiedAt = now - (2 * dayMs),
                    size = 245760, // 240 KB
                    pageCount = 2,
                    summary = "Comprehensive software engineering resume highlighting 4 years of Android & Kotlin development, Jetpack Compose mastery, Room DB architectures, REST APIs, and team leadership.",
                    extractedText = """
                        JOHN DOE - SENIOR MOBILE ENGINEER
                        Email: john.doe@example.com | Phone: +1 555-0199 | San Francisco, CA
                        
                        SUMMARY
                        Results-driven Senior Android Engineer with extensive experience designing and deploying high-performance mobile applications using Kotlin, Jetpack Compose, Coroutines, Flow, and clean MVVM architecture.
                        
                        EXPERIENCE
                        Lead Android Developer — TechCorp Inc. (2022 - Present)
                        • Spearheaded migration of flagship product to Jetpack Compose Material 3, reducing code volume by 35% and improving UI rendering speed.
                        • Integrated offline-first database using Room and local vector caching for millisecond search latency.
                        • Mentored 6 junior engineers and established continuous integration pipelines.
                        
                        Mobile Software Engineer — AppVenture Labs (2020 - 2022)
                        • Built camera-based document scanning flows using CameraX and ML Kit Text Recognition with 98% accuracy.
                        • Integrated RESTful microservices with Retrofit and Moshi for secure document transmission.
                        
                        EDUCATION
                        Bachelor of Science in Computer Science — State University (2016 - 2020)
                        GPA: 3.85 / 4.0. Relevant coursework: Distributed Systems, Algorithms, Artificial Intelligence.
                        
                        SKILLS
                        Languages: Kotlin, Java, Python, SQL, C++
                        Frameworks: Jetpack Compose, CameraX, Room, ML Kit, Retrofit, Coroutines, WorkManager
                    """.trimIndent(),
                    isFavorite = true,
                    issueDate = now - (60 * dayMs),
                    expiryDate = null,
                    processingStatus = "COMPLETED"
                ),
                DocumentEntity(
                    id = 2,
                    name = "Python_DataScience_Certificate.pdf",
                    mimeType = "application/pdf",
                    fileUri = "asset://mock/python_cert.pdf",
                    categoryId = 4, // Certificates
                    createdAt = now - (15 * dayMs),
                    modifiedAt = now - (15 * dayMs),
                    size = 184320, // 180 KB
                    pageCount = 1,
                    summary = "Professional verification certificate for Advanced Python Programming and Machine Learning Foundations with Honors issued by Stanford Online.",
                    extractedText = """
                        STANFORD ONLINE ACADEMY
                        CERTIFICATE OF COMPLETION
                        
                        This is to certify that
                        JOHN DOE
                        has successfully completed with Honors the specialized curriculum:
                        ADVANCED PYTHON PROGRAMMING & APPLIED MACHINE LEARNING
                        
                        Credential ID: PY-STF-99281-A
                        Issue Date: July 15, 2025
                        Expiration Date: July 15, 2028
                        Skills Acquired: NumPy, Pandas, Scikit-Learn, PyTorch, Vector Embeddings, RAG Architecture.
                    """.trimIndent(),
                    isFavorite = true,
                    issueDate = now - (180 * dayMs),
                    expiryDate = now + (365 * 2 * dayMs),
                    processingStatus = "COMPLETED"
                ),
                DocumentEntity(
                    id = 3,
                    name = "Apartment_Lease_Agreement.pdf",
                    mimeType = "application/pdf",
                    fileUri = "asset://mock/lease.pdf",
                    categoryId = 6, // Personal
                    createdAt = now - (120 * dayMs),
                    modifiedAt = now - (10 * dayMs),
                    size = 524288, // 512 KB
                    pageCount = 5,
                    summary = "Residential lease agreement for Apt 4B. Monthly rent is $1,850 payable on the 1st of each month with security deposit $1,850. Valid until next month.",
                    extractedText = """
                        RESIDENTIAL LEASE AGREEMENT
                        Premises: 742 Evergreen Terrace, Apt 4B, Springfield
                        Landlord: Horizon Properties LLC
                        Tenant: John Doe
                        
                        Term: 12 months beginning October 1, 2025 and expiring September 30, 2026.
                        Monthly Rent: $1,850.00 due on the first day of each calendar month.
                        Late fee of $50 assessed after the 5th day of the month.
                        Security Deposit: $1,850.00 held in escrow account.
                        Utilities Included: Water, Trash removal. Tenant pays electricity and internet.
                        Rules: No unauthorized subleasing. Quiet hours 10 PM - 7 AM.
                    """.trimIndent(),
                    isFavorite = false,
                    issueDate = now - (300 * dayMs),
                    expiryDate = now + (20 * dayMs), // Expiring soon!
                    processingStatus = "COMPLETED"
                ),
                DocumentEntity(
                    id = 4,
                    name = "Electricity_Utility_Bill_Aug.pdf",
                    mimeType = "application/pdf",
                    fileUri = "asset://mock/electric_bill.pdf",
                    categoryId = 5, // Bills
                    createdAt = now - (7 * dayMs),
                    modifiedAt = now - (7 * dayMs),
                    size = 112640,
                    pageCount = 1,
                    summary = "Monthly electric utility bill for August. Total amount due $78.45 due on September 18. Energy consumption: 420 kWh.",
                    extractedText = """
                        METRO ENERGY SERVICES - ELECTRIC UTILITY INVOICE
                        Account Number: 8821-4091-22
                        Service Address: 742 Evergreen Terrace, Apt 4B
                        Billing Period: July 28 - August 27
                        
                        SUMMARY OF CHARGES:
                        Previous Balance: $0.00 (Paid in full)
                        Current Electric Consumption: 420 kWh @ $0.14/kWh = $58.80
                        Distribution & Delivery Charge: $14.20
                        City Tax & Regulatory Fees: $5.45
                        TOTAL AMOUNT DUE: $78.45
                        DUE DATE: September 18, 2026
                    """.trimIndent(),
                    isFavorite = false,
                    issueDate = now - (14 * dayMs),
                    expiryDate = now + (7 * dayMs), // Expiring in 7 days!
                    processingStatus = "COMPLETED"
                ),
                DocumentEntity(
                    id = 5,
                    name = "University_Student_ID.jpg",
                    mimeType = "image/jpeg",
                    fileUri = "asset://mock/student_id.jpg",
                    categoryId = 1, // Education
                    createdAt = now - (60 * dayMs),
                    modifiedAt = now - (60 * dayMs),
                    size = 320000,
                    pageCount = 1,
                    summary = "State University official Student ID card for John Doe, Major: Computer Science. Student ID #982410.",
                    extractedText = """
                        STATE UNIVERSITY - STUDENT IDENTITY CARD
                        Name: John Doe
                        Student ID: 982410
                        Department: School of Computing & Engineering
                        Status: Active Graduate Student
                        Valid Through: December 31, 2026
                        Library Access: Tier 1 | Lab Access: Building C & E
                    """.trimIndent(),
                    isFavorite = true,
                    issueDate = now - (365 * dayMs),
                    expiryDate = now + (110 * dayMs),
                    processingStatus = "COMPLETED"
                )
            )

            for (doc in sampleDocs) {
                docDao.insertDocument(doc)
            }

            // 3. Prepopulate tags
            val tags = listOf(
                DocumentTagEntity(documentId = 1, tag = "Resume"),
                DocumentTagEntity(documentId = 1, tag = "Android"),
                DocumentTagEntity(documentId = 1, tag = "Kotlin"),
                DocumentTagEntity(documentId = 1, tag = "Career"),
                DocumentTagEntity(documentId = 2, tag = "Python"),
                DocumentTagEntity(documentId = 2, tag = "Certificate"),
                DocumentTagEntity(documentId = 2, tag = "Stanford"),
                DocumentTagEntity(documentId = 2, tag = "MachineLearning"),
                DocumentTagEntity(documentId = 3, tag = "Lease"),
                DocumentTagEntity(documentId = 3, tag = "Apartment"),
                DocumentTagEntity(documentId = 3, tag = "Housing"),
                DocumentTagEntity(documentId = 4, tag = "Bill"),
                DocumentTagEntity(documentId = 4, tag = "Utility"),
                DocumentTagEntity(documentId = 4, tag = "Electricity"),
                DocumentTagEntity(documentId = 5, tag = "ID"),
                DocumentTagEntity(documentId = 5, tag = "University"),
                DocumentTagEntity(documentId = 5, tag = "Education")
            )
            for (tag in tags) {
                docDao.insertTag(tag)
            }

            // 4. Prepopulate chunks for RAG semantic search
            val chunks = listOf(
                DocumentChunkEntity(
                    documentId = 1,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "John Doe, Senior Mobile Engineer. 4 years Android & Kotlin development, Jetpack Compose, Room, CameraX, and clean architecture.",
                    embeddingJson = "{\"keywords\":[\"john\",\"doe\",\"android\",\"kotlin\",\"engineer\",\"compose\",\"resume\"]}"
                ),
                DocumentChunkEntity(
                    documentId = 1,
                    pageNumber = 2,
                    chunkIndex = 1,
                    chunkText = "Bachelor of Science in Computer Science, State University, GPA 3.85. Coursework: Distributed Systems, Algorithms, Artificial Intelligence.",
                    embeddingJson = "{\"keywords\":[\"education\",\"degree\",\"computer\",\"science\",\"university\",\"gpa\"]}"
                ),
                DocumentChunkEntity(
                    documentId = 2,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Stanford Online Academy Certificate of Completion: John Doe completed Advanced Python Programming & Applied Machine Learning with Honors. Credential ID PY-STF-99281-A.",
                    embeddingJson = "{\"keywords\":[\"stanford\",\"certificate\",\"python\",\"machine\",\"learning\",\"honors\"]}"
                ),
                DocumentChunkEntity(
                    documentId = 3,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Residential Lease Agreement for 742 Evergreen Terrace Apt 4B. Landlord: Horizon Properties LLC. Rent: $1,850/month due on 1st. Term expires September 30, 2026.",
                    embeddingJson = "{\"keywords\":[\"lease\",\"apartment\",\"rent\",\"1850\",\"tenant\",\"landlord\",\"deposit\"]}"
                ),
                DocumentChunkEntity(
                    documentId = 4,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "Metro Energy Services Electric Utility Invoice. Total amount due: $78.45 due on September 18, 2026. Consumption: 420 kWh.",
                    embeddingJson = "{\"keywords\":[\"electric\",\"utility\",\"bill\",\"energy\",\"78.45\",\"due\",\"september\"]}"
                ),
                DocumentChunkEntity(
                    documentId = 5,
                    pageNumber = 1,
                    chunkIndex = 0,
                    chunkText = "State University Student Identity Card for John Doe, ID #982410, School of Computing. Valid through Dec 31, 2026.",
                    embeddingJson = "{\"keywords\":[\"student\",\"id\",\"university\",\"card\",\"identity\",\"college\"]}"
                )
            )
            docDao.insertChunks(chunks)
        }
    }
}
