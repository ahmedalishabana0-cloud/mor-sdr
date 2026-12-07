package com.example.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val projectNumber: String = "",
    val client: String = "",
    val consultant: String = "",
    val contractor: String = "",
    val location: String = "",
    val coordinateSystem: String = "UTM",
    val datum: String = "WGS84",
    val projection: String = "Transverse Mercator",
    val zone: String = "36N",
    val units: String = "Meters",
    val scaleFactor: Double = 1.0,
    val creationDate: String = "",
    val notes: String = "",
    val isArchived: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "survey_points",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId"), Index("pointNumber")]
)
data class SurveyPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val pointNumber: String,
    val code: String = "",
    val northing: Double,
    val easting: Double,
    val elevation: Double = 0.0,
    val description: String = "",
    val source: String = "Manual",
    val date: String = "",
    val time: String = "",
    val accuracy: Double? = null
)

@Entity(
    tableName = "observations",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ObservationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val stationName: String,
    val backsightName: String,
    val targetName: String,
    val face: String = "FL",
    val horizontalAngleDeg: Double,
    val verticalAngleDeg: Double,
    val slopeDistance: Double,
    val horizontalDistance: Double,
    val deltaElevation: Double,
    val instrumentHeight: Double,
    val prismHeight: Double,
    val prismConstantMm: Double = 0.0,
    val computedN: Double,
    val computedE: Double,
    val computedZ: Double,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "benchmarks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class BenchmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val bmName: String,
    val refN: Double,
    val refE: Double,
    val refZ: Double,
    val finalN: Double,
    val finalE: Double,
    val finalZ: Double,
    val stdDevN: Double,
    val stdDevE: Double,
    val stdDevZ: Double,
    val qualityStatus: String,
    val observationCount: Int,
    val observationsJson: String,
    val reportSummary: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "file_history",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class FileHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val projectId: Long,
    val operation: String,
    val format: String,
    val fileName: String,
    val pointCount: Int,
    val status: String,
    val details: String = "",
    val timestamp: Long = System.currentTimeMillis()
)
