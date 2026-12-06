package com.airlesskv.isekaidarudere.data.local;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.List;

@Dao
public interface AnimeDao {

    @Query("SELECT * FROM anime_entries WHERE seasonSlug = :seasonSlug " +
            "ORDER BY CASE WHEN premieredOn IS NULL OR premieredOn = '' THEN 1 ELSE 0 END, " +
            "premieredOn ASC, title ASC")
    List<AnimeEntity> getBySeason(String seasonSlug);

    @Query("SELECT * FROM anime_entries " +
            "ORDER BY CASE WHEN premieredOn IS NULL OR premieredOn = '' THEN 1 ELSE 0 END, " +
            "premieredOn ASC, title ASC")
    List<AnimeEntity> getAll();

    @Query("SELECT a.* FROM anime_entries a " +
            "JOIN anime_fts ON a.rowid = anime_fts.rowid " +
            "WHERE anime_fts MATCH :ftsQuery AND a.seasonSlug = :seasonSlug " +
            "ORDER BY CASE WHEN a.premieredOn IS NULL OR a.premieredOn = '' THEN 1 ELSE 0 END, " +
            "a.premieredOn ASC, a.title ASC LIMIT :limit")
    List<AnimeEntity> searchFts(String ftsQuery, String seasonSlug, int limit);

    @Query("SELECT a.* FROM anime_entries a " +
            "JOIN anime_fts ON a.rowid = anime_fts.rowid " +
            "WHERE anime_fts MATCH :ftsQuery " +
            "ORDER BY CASE WHEN a.premieredOn IS NULL OR a.premieredOn = '' THEN 1 ELSE 0 END, " +
            "a.premieredOn ASC, a.title ASC LIMIT :limit")
    List<AnimeEntity> searchFtsAll(String ftsQuery, int limit);

    @Query("SELECT * FROM anime_entries WHERE seasonSlug = :seasonSlug AND (" +
            "title LIKE '%' || :keyword || '%' OR " +
            "titleEnglish LIKE '%' || :keyword || '%' OR " +
            "studio LIKE '%' || :keyword || '%' OR " +
            "genres LIKE '%' || :keyword || '%' OR " +
            "synopsis LIKE '%' || :keyword || '%') " +
            "ORDER BY CASE WHEN premieredOn IS NULL OR premieredOn = '' THEN 1 ELSE 0 END, " +
            "premieredOn ASC, title ASC")
    List<AnimeEntity> searchLike(String keyword, String seasonSlug);

    @Query("SELECT * FROM anime_entries WHERE " +
            "title LIKE '%' || :keyword || '%' OR " +
            "titleEnglish LIKE '%' || :keyword || '%' OR " +
            "studio LIKE '%' || :keyword || '%' OR " +
            "genres LIKE '%' || :keyword || '%' OR " +
            "synopsis LIKE '%' || :keyword || '%' " +
            "ORDER BY CASE WHEN premieredOn IS NULL OR premieredOn = '' THEN 1 ELSE 0 END, " +
            "premieredOn ASC, title ASC")
    List<AnimeEntity> searchLikeAll(String keyword);

    @Query("SELECT * FROM anime_entries WHERE " +
            "(premieredOn IS NOT NULL AND premieredOn != '') OR " +
            "(nextAiringAt IS NOT NULL AND nextAiringAt != '') " +
            "ORDER BY premieredOn ASC, title ASC")
    List<AnimeEntity> getWithSchedule();

    @Query("SELECT DISTINCT seasonSlug FROM anime_entries WHERE seasonSlug IS NOT NULL AND seasonSlug != '' ORDER BY syncedAt DESC")
    List<String> getCachedSeasonSlugs();

    @Query("SELECT id FROM anime_entries WHERE seasonSlug = :seasonSlug")
    List<String> getIdsForSeason(String seasonSlug);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<AnimeEntity> entries);

    @Query("DELETE FROM anime_entries WHERE seasonSlug = :seasonSlug")
    void deleteBySeason(String seasonSlug);

    @Transaction
    default void replaceSeason(String seasonSlug, List<AnimeEntity> entries) {
        deleteBySeason(seasonSlug);
        if (entries != null && !entries.isEmpty()) {
            insertAll(entries);
        }
    }

    @Query("DELETE FROM anime_entries")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM anime_entries")
    int count();

    @Query("SELECT COUNT(*) FROM anime_entries WHERE seasonSlug = :seasonSlug")
    int countForSeason(String seasonSlug);
}
