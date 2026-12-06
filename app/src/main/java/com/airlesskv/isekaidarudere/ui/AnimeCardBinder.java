package com.airlesskv.isekaidarudere.ui;

import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;
import com.airlesskv.isekaidarudere.R;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.repository.AnimeRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Binds an AnimeEntity into a rich card with cover art, isekai type badge,
 * score, studio, prequel/sequel relation summary, collapsible synopsis, and MAL/AniList links.
 */
public final class AnimeCardBinder {

    private AnimeCardBinder() {}

    public static View buildCard(UiKit ui, AnimeEntity item) {
        LinearLayout outer = ui.card();
        outer.setPadding(ui.dp(14), ui.dp(14), ui.dp(14), ui.dp(12));

        // Top row: cover thumbnail + title/badges/metadata
        LinearLayout top = ui.row();
        top.setGravity(Gravity.TOP);

        ImageView cover = new ImageView(ui.activity);
        cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
        cover.setBackground(ui.roundDrawable(ui.pale, 10));
        cover.setClipToOutline(true);
        cover.setContentDescription(item.displayTitle() + " cover");

        GradientDrawable placeholder = new GradientDrawable();
        placeholder.setColor(ui.pale);
        placeholder.setCornerRadius(ui.dp(10));
        placeholder.setSize(ui.dp(74), ui.dp(104));

        if (item.coverUrl != null && !item.coverUrl.isEmpty()) {
            Glide.with(ui.activity)
                    .load(item.coverUrl)
                    .placeholder(placeholder)
                    .error(placeholder)
                    .centerCrop()
                    .into(cover);
            cover.setOnClickListener(v -> ui.showFullImage(item.coverUrl));
        } else {
            cover.setImageDrawable(placeholder);
        }
        top.addView(cover, ui.params(74, 104));

        LinearLayout info = ui.column();
        info.setPadding(ui.dp(12), 0, 0, 0);

        TextView title = ui.text(item.displayTitle(), 15, ui.dark, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);

        String secondary = item.secondaryTitle();
        if (!secondary.isEmpty()) {
            TextView sub = ui.text(secondary, 11, ui.muted, false);
            sub.setMaxLines(1);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams sp = ui.params(-1, -2);
            sp.topMargin = ui.dp(2);
            info.addView(sub, sp);
        }

        // Badge row: Type + Format + Score + New/Sequel
        LinearLayout badges = ui.row();
        LinearLayout.LayoutParams brp = ui.params(-1, -2);
        brp.topMargin = ui.dp(6);

        int typeFg;
        int typeBg;
        if ("reverse".equalsIgnoreCase(item.isekaiType)) {
            typeFg = ui.activity.getColor(R.color.cat_event);
            typeBg = ui.activity.getColor(R.color.cat_event_bg);
        } else if ("vrmmo_trapped".equalsIgnoreCase(item.isekaiType)) {
            typeFg = ui.activity.getColor(R.color.cat_exam);
            typeBg = ui.activity.getColor(R.color.cat_exam_bg);
        } else {
            typeFg = ui.activity.getColor(R.color.cat_general);
            typeBg = ui.activity.getColor(R.color.cat_general_bg);
        }
        addBadge(ui, badges, item.isekaiTypeLabel(), typeFg, typeBg);

        if (item.format != null && !item.format.isEmpty()) {
            addBadge(ui, badges, item.format, ui.dark, ui.pale);
        }

        if (item.score != null && item.score > 0) {
            int scoreFg = item.score >= 7.5
                    ? ui.activity.getColor(R.color.cat_scholarship)
                    : ui.activity.getColor(R.color.cat_exam);
            int scoreBg = item.score >= 7.5
                    ? ui.activity.getColor(R.color.cat_scholarship_bg)
                    : ui.activity.getColor(R.color.cat_exam_bg);
            addBadge(ui, badges, "★ " + String.format(Locale.US, "%.2f", item.score), scoreFg, scoreBg);
        }
        info.addView(badges, brp);

        // Metadata summary: Episodes · Studio · Premiere/Broadcast
        List<String> metaParts = new ArrayList<>();
        if (item.episodes != null && item.episodes > 0) {
            metaParts.add(item.episodes + (item.episodes == 1 ? " ep" : " eps"));
        }
        if (item.studio != null && !item.studio.isEmpty()) {
            metaParts.add(item.studio);
        }
        if (item.premieredOn != null && !item.premieredOn.isEmpty()) {
            String sched = item.premieredOn;
            if (item.broadcastDay != null && !item.broadcastDay.isEmpty()) {
                sched += " (" + item.broadcastDay + ")";
            }
            metaParts.add(sched);
        } else if (item.broadcastDay != null && !item.broadcastDay.isEmpty()) {
            metaParts.add(item.broadcastDay);
        }
        if (!metaParts.isEmpty()) {
            TextView meta = ui.text(String.join("  •  ", metaParts), 11, ui.muted, false);
            meta.setMaxLines(2);
            meta.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams mp = ui.params(-1, -2);
            mp.topMargin = ui.dp(6);
            info.addView(meta, mp);
        }

        // Sequel / New badge line
        List<AnimeRepository.AnimeRelation> derivs = AnimeRepository.getDerivativeRelations(item);
        if (derivs.isEmpty() && !item.isSequel) {
            TextView newBadge = ui.badge("New Anime",
                    ui.activity.getColor(R.color.cat_scholarship),
                    ui.activity.getColor(R.color.cat_scholarship_bg));
            LinearLayout.LayoutParams nbp = ui.params(-2, -2);
            nbp.topMargin = ui.dp(6);
            info.addView(newBadge, nbp);
        } else {
            StringBuilder relText = new StringBuilder();
            int shown = 0;
            for (AnimeRepository.AnimeRelation r : derivs) {
                if (shown++ >= 2) break;
                if (relText.length() > 0) relText.append("\n");
                relText.append(r.relationType.replace('_', ' '))
                        .append(": ")
                        .append(r.title);
            }
            if (relText.length() == 0) relText.append("Sequel / Continuation");
            TextView relTv = ui.text(relText.toString(), 11,
                    ui.activity.getColor(R.color.cat_event), true);
            relTv.setMaxLines(2);
            relTv.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams rlp = ui.params(-1, -2);
            rlp.topMargin = ui.dp(6);
            info.addView(relTv, rlp);
        }

        top.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        outer.addView(top);

        // Collapsible synopsis
        String syn = item.synopsis == null ? "" : item.synopsis.trim();
        if (!syn.isEmpty()) {
            TextView synTv = ui.text(syn, 13, ui.body, false);
            synTv.setLineSpacing(ui.dp(3), 1f);
            synTv.setMaxLines(3);
            synTv.setEllipsize(TextUtils.TruncateAt.END);

            LinearLayout.LayoutParams syp = ui.params(-1, -2);
            syp.topMargin = ui.dp(10);
            outer.addView(synTv, syp);

            if (syn.length() > 140) {
                TextView toggle = ui.text("Read more  ▾", 11, ui.blue, true);
                toggle.setPadding(0, ui.dp(4), 0, ui.dp(4));
                final boolean[] expanded = {false};
                toggle.setOnClickListener(v -> {
                    expanded[0] = !expanded[0];
                    synTv.setMaxLines(expanded[0] ? Integer.MAX_VALUE : 3);
                    synTv.setEllipsize(expanded[0] ? null : TextUtils.TruncateAt.END);
                    toggle.setText(expanded[0] ? "Show less  ▴" : "Read more  ▾");
                });
                outer.addView(toggle, ui.params(-2, -2));
            }
        }

        // Divider + Footer
        View divider = new View(ui.activity);
        divider.setBackgroundColor(ui.activity.getColor(R.color.divider));
        LinearLayout.LayoutParams dvp = ui.params(-1, 1);
        dvp.topMargin = ui.dp(10);
        outer.addView(divider, dvp);

        LinearLayout footer = ui.row();
        footer.setGravity(Gravity.CENTER_VERTICAL);

        String genres = (item.genres != null && !item.genres.isEmpty()) ? item.genres : "Isekai";
        TextView genresTv = ui.text(genres, 10, ui.muted, false);
        genresTv.setMaxLines(1);
        genresTv.setEllipsize(TextUtils.TruncateAt.END);
        footer.addView(genresTv, new LinearLayout.LayoutParams(0, -2, 1));

        if (item.anilistUrl != null && !item.anilistUrl.isEmpty()) {
            TextView alBtn = ui.text("AniList ↗", 11, ui.muted, true);
            alBtn.setPadding(ui.dp(10), ui.dp(6), ui.dp(4), ui.dp(4));
            alBtn.setOnClickListener(v -> ui.openUrl(item.anilistUrl));
            footer.addView(alBtn);
        }

        if (item.malUrl != null && !item.malUrl.isEmpty()) {
            TextView malBtn = ui.text("MAL ↗", 12, ui.blue, true);
            malBtn.setPadding(ui.dp(10), ui.dp(6), 0, ui.dp(4));
            malBtn.setOnClickListener(v -> ui.openUrl(item.malUrl));
            footer.addView(malBtn);
        }

        LinearLayout.LayoutParams fp = ui.params(-1, -2);
        fp.topMargin = ui.dp(4);
        outer.addView(footer, fp);

        return outer;
    }

    private static void addBadge(UiKit ui, LinearLayout row, String label, int fg, int bg) {
        TextView b = ui.badge(label, fg, bg);
        LinearLayout.LayoutParams p = ui.params(-2, -2);
        p.rightMargin = ui.dp(6);
        row.addView(b, p);
    }
}
