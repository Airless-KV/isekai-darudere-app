package com.airlesskv.isekaidarudere.data.local;

import android.content.Context;

import androidx.room.Database;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.airlesskv.isekaidarudere.sync.SyncState;

@Database(
        entities = {AnimeEntity.class, AnimeFts.class},
        version = 1,
        exportSchema = false
)
public abstract class AnimeDatabase extends RoomDatabase {

    private static volatile AnimeDatabase INSTANCE;

    public abstract AnimeDao animeDao();

    public static AnimeDatabase getInstance(final Context context) {
        if (INSTANCE == null) {
            synchronized (AnimeDatabase.class) {
                if (INSTANCE == null) {
                    INSTANCE = Room.databaseBuilder(
                                    context.getApplicationContext(),
                                    AnimeDatabase.class,
                                    "isekai_darudere_database"
                            )
                            .fallbackToDestructiveMigration(true)
                            .addCallback(new Callback() {
                                @Override
                                public void onCreate(SupportSQLiteDatabase db) {
                                    SyncState.reset(context.getApplicationContext());
                                }

                                @Override
                                public void onDestructiveMigration(SupportSQLiteDatabase db) {
                                    SyncState.reset(context.getApplicationContext());
                                }
                            })
                            .build();
                }
            }
        }
        return INSTANCE;
    }
}
