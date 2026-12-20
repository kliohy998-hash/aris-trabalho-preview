package app.aristrabalho

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "agents")
data class AgentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val specialty: String = "",
    val persona: String = "",
    val colorHex: Int = -8931905,
    val avatarUrl: String = "",
    val baseUrl: String = "",
    val model: String = "",
    val apiKeyCipher: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agentId: Long = 0,
    val groupId: Long = 0,
    val senderName: String = "",
    val role: String = "user",
    val content: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "groups")
data class GroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val coordinatorId: Long = 0,
    val memberIdsCsv: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val agentId: Long = 0,
    val status: String = "pendente",
    val result: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val agentId: Long = 0,
    val title: String = "",
    val content: String = "",
    val useInPrompt: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface AgentDao {
    @Query("SELECT * FROM agents ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<AgentEntity>>

    @Query("SELECT * FROM agents WHERE id = :id")
    suspend fun getById(id: Long): AgentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(agent: AgentEntity): Long

    @Update
    suspend fun update(agent: AgentEntity)

    @Query("DELETE FROM agents WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM agents WHERE name LIKE '%' || :q || '%' OR specialty LIKE '%' || :q || '%' OR persona LIKE '%' || :q || '%' ORDER BY name COLLATE NOCASE ASC")
    suspend fun search(q: String): List<AgentEntity>
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE groupId = 0 AND agentId = :agentId ORDER BY id ASC")
    fun observeAgent(agentId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE groupId = :groupId ORDER BY id ASC")
    fun observeGroup(groupId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE groupId = 0 AND agentId = :agentId ORDER BY id ASC")
    suspend fun historyAgent(agentId: Long): List<MessageEntity>

    @Query("SELECT * FROM messages WHERE groupId = :groupId ORDER BY id ASC")
    suspend fun historyGroup(groupId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(message: MessageEntity): Long

    @Query("DELETE FROM messages WHERE groupId = 0 AND agentId = :agentId")
    suspend fun deleteAgentChat(agentId: Long)

    @Query("DELETE FROM messages WHERE groupId = :groupId")
    suspend fun deleteGroupChat(groupId: Long)

    @Query("DELETE FROM messages WHERE agentId = :agentId")
    suspend fun deleteByAgent(agentId: Long)

    @Query("SELECT * FROM messages WHERE content LIKE '%' || :q || '%' ORDER BY id DESC LIMIT 100")
    suspend fun search(q: String): List<MessageEntity>
}

@Dao
interface GroupDao {
    @Query("SELECT * FROM groups ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<GroupEntity>>

    @Query("SELECT * FROM groups WHERE id = :id")
    suspend fun getById(id: Long): GroupEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(group: GroupEntity): Long

    @Update
    suspend fun update(group: GroupEntity)

    @Query("DELETE FROM groups WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM tasks WHERE title LIKE '%' || :q || '%' OR description LIKE '%' || :q || '%' OR result LIKE '%' || :q || '%' ORDER BY updatedAt DESC LIMIT 100")
    suspend fun search(q: String): List<TaskEntity>
}

@Dao
interface MemoryDao {
    @Query("SELECT * FROM memories ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE agentId = :agentId ORDER BY createdAt DESC, id DESC")
    suspend fun listByAgent(agentId: Long): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: MemoryEntity): Long

    @Update
    suspend fun update(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM memories WHERE agentId = :agentId")
    suspend fun deleteByAgent(agentId: Long)

    @Query("SELECT * FROM memories WHERE title LIKE '%' || :q || '%' OR content LIKE '%' || :q || '%' ORDER BY createdAt DESC LIMIT 100")
    suspend fun search(q: String): List<MemoryEntity>
}

@Database(
    entities = [AgentEntity::class, MessageEntity::class, GroupEntity::class, TaskEntity::class, MemoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun agentDao(): AgentDao
    abstract fun messageDao(): MessageDao
    abstract fun groupDao(): GroupDao
    abstract fun taskDao(): TaskDao
    abstract fun memoryDao(): MemoryDao
}
