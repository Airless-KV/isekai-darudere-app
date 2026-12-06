package com.airlesskv.isekaidarudere;

import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.repository.AnimeRepository;

import org.junit.Test;

import java.util.List;

import static org.junit.Assert.*;

public class AnimeRepositoryTest {

    @Test
    public void sanitizesFtsQueriesSafely() {
        assertEquals("slime* reincarnation*", AnimeRepository.toFtsQuery("Slime: Reincarnation!", " "));
        assertEquals("slime* OR fantasy*", AnimeRepository.toFtsQuery("slime or fantasy", " OR "));
        assertEquals("", AnimeRepository.toFtsQuery("a", " "));
    }

    @Test
    public void extractsDerivativeRelationsAndContinuationStatus() {
        AnimeEntity entity = new AnimeEntity("fall-2026::mal-10", "mal-10", "fall-2026");
        entity.isSequel = false;
        entity.relationsJson = "[" +
                "{\"relation_type\":\"PREQUEL\",\"title\":\"First Season\",\"format\":\"TV\",\"url\":\"https://myanimelist.net/anime/1\"}," +
                "{\"relation_type\":\"SEQUEL\",\"title\":\"Third Season\",\"format\":\"TV\",\"url\":\"https://myanimelist.net/anime/20\"}" +
                "]";

        List<AnimeRepository.AnimeRelation> derivs = AnimeRepository.getDerivativeRelations(entity);
        assertEquals(1, derivs.size());
        assertEquals("PREQUEL", derivs.get(0).relationType);
        assertTrue(AnimeRepository.isContinuation(entity));
    }
}
