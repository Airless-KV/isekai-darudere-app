package com.airlesskv.isekaidarudere.data.local;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Fts4;
import androidx.room.FtsOptions;
import androidx.room.PrimaryKey;

/**
 * Full-Text Search index over anime entries.
 * Room maintains triggers automatically against anime_entries.
 */
@Fts4(contentEntity = AnimeEntity.class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "anime_fts")
public class AnimeFts {

    @PrimaryKey
    @ColumnInfo(name = "rowid")
    public int rowid;

    public String title;
    public String titleEnglish;
    public String titleNative;
    public String studio;
    public String genres;
    public String synopsis;
    public String isekaiType;
    public String seasonSlug;
}
