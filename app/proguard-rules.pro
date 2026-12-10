# Room, WorkManager, Compose and AndroidX ship their own consumer rules.
# Keep line numbers in crash reports; the mapping file is produced next to the bundle.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# The backup file format (data/backup): kotlinx.serialization ships its own rules, kept explicit here because a
# release build that cannot read backups would lose user data on restore.
-keepclassmembers class app.garage_manager.data.backup.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class app.garage_manager.data.backup.**$$serializer { *; }
