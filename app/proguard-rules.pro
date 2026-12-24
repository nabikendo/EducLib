# Regras do R8 para o build de release do EducLib (e para o r8Test, que copia o release).
# As bibliotecas (Compose, Room, WorkManager, OkHttp, Coil, Moshi, kotlin-reflect, ZXing) já trazem as
# próprias regras; aqui ficam só as que dependem do código do app, mais algumas repetidas de propósito.

# Números de linha nos relatos de falha. O mapping.txt de cada build fica como artefato no GitHub Actions
# e traduz os nomes ofuscados de volta.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# --- Backup JSON (shared/.../data/BackupFormat.kt) ---
# O backup usa Moshi por reflexão (KotlinJsonAdapterFactory). Os nomes dos campos dessas classes viram as
# chaves do JSON, e o kotlin-reflect lê os metadados Kotlin delas. Se o R8 renomear ou remover algo aqui,
# backups antigos deixam de abrir e os novos saem com chaves erradas, inclusive para o app do computador.
-keepattributes Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault
-keep class kotlin.Metadata { *; }
-keep class com.example.data.BackupPayload { *; }
-keep class com.example.data.*Entity { *; }
-keep interface com.example.data.Tracked { *; }

# --- Room ---
# O Room acha a implementação gerada (AppDatabase_Impl) pelo nome. A biblioteca já mantém isso; fica
# repetido para não depender só dela.
-keep class * extends androidx.room.RoomDatabase { <init>(); }

# --- WorkManager ---
# O WorkManager guarda no banco dele o nome da classe de cada lembrete agendado. Se o nome mudar numa
# atualização, os lembretes já agendados não encontram mais a classe.
-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# --- ARCore (varredura 3D da biblioteca) ---
# O código nativo do ARCore chama classes Java pelo nome.
-keep class com.google.ar.core.** { *; }
-dontwarn com.google.ar.core.**
