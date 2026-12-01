#!/usr/bin/env python3
"""Offline unit tests for generate_seasonal_isekai.py."""

from __future__ import annotations

import csv
import datetime as dt
import io
import json
import sys
import tempfile
import unittest
import urllib.error
import xml.etree.ElementTree as ET
from pathlib import Path
from unittest import mock

sys.path.insert(0, str(Path(__file__).resolve().parent))
import generate_seasonal_isekai as gen  # noqa: E402


class SeasonResolutionTests(unittest.TestCase):
    def test_defaults_from_dates(self) -> None:
        self.assertEqual(gen.resolve_season(dt.date(2026, 1, 15)), ("WINTER", 2026))
        self.assertEqual(gen.resolve_season(dt.date(2026, 4, 1)), ("SPRING", 2026))
        self.assertEqual(gen.resolve_season(dt.date(2026, 8, 20)), ("SUMMER", 2026))
        self.assertEqual(gen.resolve_season(dt.date(2026, 11, 30)), ("FALL", 2026))

    def test_next_season_rollover(self) -> None:
        self.assertEqual(
            gen.resolve_season(dt.date(2026, 11, 30), next_season=True),
            ("WINTER", 2027),
        )
        self.assertEqual(
            gen.resolve_season(season="spring", year=2027, next_season=True),
            ("SUMMER", 2027),
        )

    def test_invalid_season_raises(self) -> None:
        with self.assertRaises(ValueError):
            gen.resolve_season(season="autumn", year=2026)

    def test_resolve_tag_filter(self) -> None:
        self.assertEqual(gen.resolve_tag_filter(), ("Isekai", 62, "isekai"))
        self.assertEqual(gen.resolve_tag_filter("Fantasy"), ("Fantasy", None, "fantasy"))
        self.assertEqual(
            gen.resolve_tag_filter("Slice of Life", 36),
            ("Slice of Life", 36, "slice-of-life"),
        )


class FilteringAndFetchTests(unittest.TestCase):
    def test_matches_mal_tag(self) -> None:
        self.assertTrue(gen.matches_mal_tag({"themes": [{"mal_id": 62, "name": "Isekai"}]}))
        self.assertTrue(gen.matches_mal_tag({"genres": [{"mal_id": 999, "name": "Isekai"}]}))
        self.assertFalse(gen.matches_mal_tag({"themes": [{"mal_id": 10, "name": "Fantasy"}]}))
        # Custom tag without mal_id=62 should not accidentally match Isekai
        self.assertFalse(
            gen.matches_mal_tag(
                {"themes": [{"mal_id": 62, "name": "Isekai"}]},
                tag_name="Fantasy",
                mal_genre_id=None,
            )
        )
        self.assertTrue(
            gen.matches_mal_tag(
                {"genres": [{"mal_id": 10, "name": "Fantasy"}]},
                tag_name="Fantasy",
                mal_genre_id=None,
            )
        )

    def test_anilist_uses_genre_in_for_official_genres_and_tag_in_for_tags(self) -> None:
        seen_vars: list[dict] = []

        def fake_req(url: str, **kwargs):
            seen_vars.append(kwargs["payload"]["variables"])
            return {"data": {"Page": {"pageInfo": {"hasNextPage": False}, "media": []}}}

        gen.fetch_anilist_season(2026, "fall", tag_name="Isekai", request_fn=fake_req)
        gen.fetch_anilist_season(2026, "fall", tag_name="Fantasy", request_fn=fake_req)
        gen.fetch_anilist_season(2026, "fall", tag_name="slice of life", request_fn=fake_req)

        self.assertEqual(seen_vars[0].get("tag"), ["Isekai", "Reverse Isekai"])
        self.assertNotIn("genre", seen_vars[0])
        self.assertEqual(seen_vars[1].get("genre"), ["Fantasy"])
        self.assertNotIn("tag", seen_vars[1])
        self.assertEqual(seen_vars[2].get("genre"), ["Slice of Life"])

    def test_fetch_jikan_season_paginates_filters_and_dedups(self) -> None:
        calls: list[str] = []

        def fake_req(url: str, **kwargs):
            calls.append(url)
            if "page=1" in url:
                return {
                    "pagination": {"has_next_page": True},
                    "data": [
                        {
                            "mal_id": 101,
                            "title": "Isekai Show A",
                            "themes": [{"mal_id": 62, "name": "Isekai"}],
                        },
                        {
                            "mal_id": 102,
                            "title": "Slice of Life Show",
                            "themes": [{"mal_id": 63, "name": "Iyashikei"}],
                        },
                    ],
                }
            return {
                "pagination": {"has_next_page": False},
                "data": [
                    {
                        "mal_id": 101,
                        "title": "Isekai Show A Duplicate",
                        "themes": [{"mal_id": 62, "name": "Isekai"}],
                    },
                    {
                        "mal_id": 103,
                        "title": "Isekai Show B",
                        "themes": [{"mal_id": 62, "name": "Isekai"}],
                    },
                ],
            }

        results = gen.fetch_jikan_season(2026, "fall", include_continuing=True, request_fn=fake_req)
        self.assertEqual([r["mal_id"] for r in results], [101, 103])
        self.assertEqual(len(calls), 2)
        self.assertIn("sfw=true", calls[0])
        self.assertIn("continuing=true", calls[0])

    def test_fetch_anilist_season_merges_continuing(self) -> None:
        def fake_req(url: str, **kwargs):
            variables = kwargs["payload"]["variables"]
            if variables.get("status") == "RELEASING":
                return {
                    "data": {
                        "Page": {
                            "pageInfo": {"hasNextPage": False},
                            "media": [{"id": 2001}, {"id": 2002}],
                        }
                    }
                }
            return {
                "data": {
                    "Page": {
                        "pageInfo": {"hasNextPage": False},
                        "media": [{"id": 2001}],
                    }
                }
            }

        results = gen.fetch_anilist_season(2026, "fall", include_continuing=True, request_fn=fake_req)
        self.assertEqual([m["id"] for m in results], [2001, 2002])


class MergeAndOutputTests(unittest.TestCase):
    def test_merge_jikan_and_anilist_with_relations_and_format_filter(self) -> None:
        jikan_raw = [
            {
                "mal_id": 5001,
                "title": "Reincarnated as a Debugger",
                "title_english": "Reincarnated as a Debugger",
                "type": "TV",
                "status": "Currently Airing",
                "episodes": 12,
                "aired": {"from": "2026-10-03T00:00:00+00:00"},
                "broadcast": {"day": "Saturdays"},
                "synopsis": "Debugs dungeon bugs.",
                "url": "https://myanimelist.net/anime/5001",
                "images": {"jpg": {"large_image_url": "https://cdn.example/5001.jpg"}},
                "themes": [{"mal_id": 62, "name": "Isekai"}],
            },
            {
                "mal_id": 5002,
                "title": "Jikan Only OVA & Co.",
                "type": "OVA",
                "episodes": 1,
                "aired": {"from": "2026-11-01T00:00:00+00:00"},
                "synopsis": "Bonus episode.",
                "url": "https://myanimelist.net/anime/5002",
                "themes": [{"mal_id": 62, "name": "Isekai"}],
            },
            {
                "mal_id": 5003,
                "title": "Excluded Music Video",
                "type": "Music",
                "themes": [{"mal_id": 62, "name": "Isekai"}],
            },
        ]

        anilist_raw = [
            {
                "id": 9001,
                "idMal": 5001,
                "title": {"romaji": "Debugger Tensei", "english": "Reincarnated as a Debugger"},
                "format": "TV",
                "status": "RELEASING",
                "episodes": 12,
                "startDate": {"year": 2026, "month": 10, "day": 3},
                "description": "<p>Clean <i>HTML</i> synopsis.</p>",
                "coverImage": {"extraLarge": "https://al.example/9001.jpg"},
                "siteUrl": "https://anilist.co/anime/9001",
                "nextAiringEpisode": {"airingAt": 1796515200, "episode": 9},
                "relations": {
                    "edges": [
                        {
                            "relationType": "PREQUEL",
                            "node": {
                                "id": 8000,
                                "idMal": 4000,
                                "type": "ANIME",
                                "format": "TV",
                                "status": "FINISHED",
                                "title": {"romaji": "Debugger S1", "english": "Debugger Season 1"},
                            },
                        },
                        {
                            "relationType": "ADAPTATION",
                            "node": {
                                "id": 7000,
                                "idMal": None,
                                "type": "MANGA",
                                "format": "NOVEL",
                                "status": "RELEASING",
                                "title": {"romaji": "Debugger LN"},
                            },
                        },
                    ]
                },
            },
            {
                "id": 9004,
                "idMal": None,
                "title": {"romaji": "AniList Exclusive ONA", "english": ""},
                "format": "ONA",
                "status": "NOT_YET_RELEASED",
                "episodes": 6,
                "startDate": {"year": 2026, "month": 12, "day": 15},
                "description": "Short spin-off.",
                "coverImage": {"large": "https://al.example/9004.jpg"},
                "siteUrl": "https://anilist.co/anime/9004",
                "relations": {"edges": []},
            },
        ]

        fallback_calls: list[int] = []

        def fake_relation_lookup(mal_id: int):
            fallback_calls.append(mal_id)
            return [
                {
                    "relation_type": "SEQUEL",
                    "mal_id": 5009,
                    "anilist_id": None,
                    "title": "Main Series",
                    "format": None,
                    "status": None,
                    "url": "https://myanimelist.net/anime/5009",
                }
            ]

        entries = gen.merge_and_filter_entries(
            jikan_raw,
            anilist_raw,
            allowed_formats=set(gen.DEFAULT_FORMATS),
            jikan_relation_lookup=fake_relation_lookup,
        )

        # Music video excluded; 5001 merged; 5002 & 9004 kept
        self.assertEqual([e["id"] for e in entries], ["mal-5001", "mal-5002", "al-9004"])
        # Fallback only called for Jikan-only 5002 (5003 skipped before lookup, 5001 matched AniList)
        self.assertEqual(fallback_calls, [5002])

        merged = entries[0]
        self.assertEqual(merged["discovered_via"], ["anilist", "jikan"])
        self.assertTrue(merged["is_sequel"])
        self.assertEqual(len(merged["relations"]), 1)  # MANGA adaptation filtered out
        self.assertEqual(merged["relations"][0]["relation_type"], "PREQUEL")
        self.assertEqual(merged["next_episode"], 9)

        # Output generation check
        dataset = gen.build_dataset("FALL", 2026, ["jikan", "anilist"], entries, generated_at="2026-11-30T00:00:00Z")
        with tempfile.TemporaryDirectory() as tmpdir:
            written = gen.write_outputs(dataset, Path(tmpdir), include_mal_xml=True)
            self.assertEqual(set(written.keys()), {"json", "csv", "md", "xml"})

            loaded = json.loads(written["json"].read_text(encoding="utf-8"))
            self.assertEqual(loaded["count"], 3)

            with written["csv"].open("r", encoding="utf-8") as fh:
                rows = list(csv.reader(fh))
            self.assertEqual(len(rows), 4)  # header + 3 entries

            md_text = written["md"].read_text(encoding="utf-8")
            self.assertIn("Seasonal Isekai List — Fall 2026", md_text)
            self.assertIn("Reincarnated as a Debugger", md_text)

            xml_root = ET.fromstring(written["xml"].read_text(encoding="utf-8"))
            anime_nodes = xml_root.findall("anime")
            # Only entries with mal_id (5001 and 5002) appear in MAL XML
            self.assertEqual([n.findtext("series_animedb_id") for n in anime_nodes], ["5001", "5002"])
            self.assertEqual(anime_nodes[1].findtext("series_title"), "Jikan Only OVA & Co.")
            self.assertEqual(anime_nodes[0].findtext("update_on_import"), "1")

    def test_custom_tag_output_filenames_and_heading(self) -> None:
        dataset = gen.build_dataset(
            "FALL",
            2026,
            ["anilist"],
            [],
            tag="Fantasy",
            tag_slug="fantasy",
            generated_at="2026-11-30T00:00:00Z",
        )
        with tempfile.TemporaryDirectory() as tmpdir:
            written = gen.write_outputs(dataset, Path(tmpdir), include_mal_xml=True)
            self.assertEqual(written["json"].name, "fantasy-fall-2026.json")
            self.assertEqual(written["csv"].name, "fantasy-fall-2026.csv")
            self.assertEqual(written["md"].name, "fantasy-fall-2026.md")
            self.assertEqual(written["xml"].name, "mal-import-fantasy-fall-2026.xml")
            self.assertIn("Seasonal Fantasy List — Fall 2026", written["md"].read_text(encoding="utf-8"))


class RetryTests(unittest.TestCase):
    def test_retries_on_429_using_retry_after(self) -> None:
        sleeps: list[float] = []
        http_err = urllib.error.HTTPError(
            url="https://api.jikan.moe/v4/seasons/now",
            code=429,
            msg="Too Many Requests",
            hdrs={"Retry-After": "2"},
            fp=io.BytesIO(b""),
        )
        ok_resp = mock.MagicMock()
        ok_resp.read.return_value = b'{"data": []}'
        ok_resp.__enter__.return_value = ok_resp
        ok_resp.__exit__.return_value = False

        with mock.patch("urllib.request.urlopen", side_effect=[http_err, ok_resp]):
            body = gen.request_json(
                "https://api.jikan.moe/v4/seasons/now",
                sleep_fn=sleeps.append,
                max_retries=2,
            )

        self.assertEqual(body, {"data": []})
        self.assertEqual(sleeps, [2.0])


class MainFallbackTests(unittest.TestCase):
    def test_main_falls_back_when_one_source_fails(self) -> None:
        with (
            mock.patch.object(gen, "fetch_jikan_season", side_effect=RuntimeError("jikan timeout")),
            mock.patch.object(
                gen,
                "fetch_anilist_season",
                return_value=[
                    {
                        "id": 9001,
                        "idMal": 5001,
                        "title": {"romaji": "Fallback Isekai"},
                        "format": "TV",
                        "status": "RELEASING",
                        "episodes": 12,
                        "startDate": {"year": 2026, "month": 10, "day": 1},
                        "relations": {"edges": []},
                    }
                ],
            ),
            mock.patch("sys.stdout", new_callable=io.StringIO) as out,
            mock.patch("sys.stderr", new_callable=io.StringIO) as err,
        ):
            code = gen.main(["--source", "both", "--dry-run", "--season", "fall", "--year", "2026"])

        self.assertEqual(code, 0)
        self.assertIn("1 entries (anilist)", out.getvalue())
        self.assertIn("Warning: Jikan fetch failed", err.getvalue())

    def test_main_fails_when_all_sources_fail(self) -> None:
        with (
            mock.patch.object(gen, "fetch_jikan_season", side_effect=RuntimeError("jikan down")),
            mock.patch.object(gen, "fetch_anilist_season", side_effect=RuntimeError("anilist down")),
            mock.patch("sys.stderr", new_callable=io.StringIO) as err,
        ):
            code = gen.main(["--source", "both", "--dry-run", "--season", "fall", "--year", "2026"])

        self.assertEqual(code, 1)
        self.assertIn("Error: all requested sources failed", err.getvalue())


if __name__ == "__main__":
    unittest.main()
