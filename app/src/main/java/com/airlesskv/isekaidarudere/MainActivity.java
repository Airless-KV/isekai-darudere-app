package com.airlesskv.isekaidarudere;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.provider.Settings;
import android.text.Editable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.airlesskv.isekaidarudere.ai.CloudAIAdapter;
import com.airlesskv.isekaidarudere.ai.LocalNanoAIEngine;
import com.airlesskv.isekaidarudere.calendar.AnimeSchedule;
import com.airlesskv.isekaidarudere.data.local.AnimeDatabase;
import com.airlesskv.isekaidarudere.data.local.AnimeEntity;
import com.airlesskv.isekaidarudere.data.model.ChatMessage;
import com.airlesskv.isekaidarudere.data.repository.AnimeRepository;
import com.airlesskv.isekaidarudere.notifications.IsekaiNotifications;
import com.airlesskv.isekaidarudere.notifications.PremiereReminders;
import com.airlesskv.isekaidarudere.sync.SyncScheduler;
import com.airlesskv.isekaidarudere.sync.SyncState;
import com.airlesskv.isekaidarudere.ui.AnimeCardBinder;
import com.airlesskv.isekaidarudere.ui.SeasonPickerDialog;
import com.airlesskv.isekaidarudere.ui.UiKit;
import com.airlesskv.isekaidarudere.util.MarkdownFormatter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final String PREFS = "isekai_prefs";
    private static final String KEY_CAL_SYNC = "calendar_sync_enabled";
    private static final String KEY_CAL_EVENT_PREFIX = "cal_event_";
    private static final String KEY_NOTIF_ASKED = "notif_permission_asked";
    private static final int REQ_CALENDAR = 42;
    private static final int REQ_NOTIFICATIONS = 43;

    private UiKit ui;
    private LinearLayout contentContainer;
    private ScrollView contentScroll;
    private SwipeRefreshLayout swipeRefresh;
    private TextView statusText;
    private View chatInputBar;
    private EditText chatInput;
    private TextView chatSend;

    private ImageView[] navIcons;
    private TextView[] navLabels;
    private int currentTab = 0;

    private AnimeRepository animeRepository;
    private final LocalNanoAIEngine nanoAIEngine = new LocalNanoAIEngine();
    private CloudAIAdapter cloudAdapter;
    private SharedPreferences prefs;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final ExecutorService chatExecutor = Executors.newSingleThreadExecutor();
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final List<ValueAnimator> skeletonAnimators = new ArrayList<>();

    private enum Filter {
        ALL("All"),
        NEW("New"),
        SEQUELS("Sequels"),
        STANDARD("Standard"),
        REVERSE("Reverse"),
        VRMMO("VRMMO"),
        TV("TV"),
        MOVIE("Movie"),
        ONA("ONA"),
        OVA("OVA/Special");

        final String label;

        Filter(String label) {
            this.label = label;
        }

        boolean matches(AnimeEntity a) {
            switch (this) {
                case NEW:
                    return !AnimeRepository.isContinuation(a);
                case SEQUELS:
                    return AnimeRepository.isContinuation(a);
                case STANDARD:
                    return a.isekaiType == null || "standard".equalsIgnoreCase(a.isekaiType);
                case REVERSE:
                    return "reverse".equalsIgnoreCase(a.isekaiType);
                case VRMMO:
                    return "vrmmo_trapped".equalsIgnoreCase(a.isekaiType);
                case TV:
                    return "TV".equalsIgnoreCase(a.format);
                case MOVIE:
                    return "MOVIE".equalsIgnoreCase(a.format);
                case ONA:
                    return "ONA".equalsIgnoreCase(a.format);
                case OVA:
                    return "OVA".equalsIgnoreCase(a.format) || "SPECIAL".equalsIgnoreCase(a.format);
                default:
                    return true;
            }
        }
    }

    private Filter currentFilter = Filter.ALL;
    private String currentQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        applySystemBarInsets();

        ui = new UiKit(this);
        cloudAdapter = new CloudAIAdapter(this);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        contentContainer = findViewById(R.id.contentContainer);
        contentScroll = findViewById(R.id.contentScroll);
        swipeRefresh = findViewById(R.id.swipeRefresh);
        statusText = findViewById(R.id.statusText);
        findViewById(R.id.notifButton).setOnClickListener(v -> showNotificationSettings());
        chatInputBar = findViewById(R.id.chatInputBar);
        chatInput = findViewById(R.id.chatInput);
        chatSend = findViewById(R.id.chatSend);

        navIcons = new ImageView[]{
                findViewById(R.id.navPostsIcon),
                findViewById(R.id.navChatIcon),
                findViewById(R.id.navCalendarIcon)
        };
        navLabels = new TextView[]{
                findViewById(R.id.navPostsLabel),
                findViewById(R.id.navChatLabel),
                findViewById(R.id.navCalendarLabel)
        };

        AnimeDatabase db = AnimeDatabase.getInstance(getApplicationContext());
        animeRepository = new AnimeRepository(db.animeDao());

        swipeRefresh.setColorSchemeColors(ui.blue);
        swipeRefresh.setProgressBackgroundColorSchemeColor(ui.cardBg);
        swipeRefresh.setOnRefreshListener(this::refreshActiveRelease);

        statusText.setOnClickListener(v -> {
            if (isOnline && SyncState.getLastError(this) != null) {
                showSyncProblem();
                return;
            }
            swipeRefresh.setRefreshing(true);
            refreshActiveRelease();
        });

        startNetworkWatch();
        updateStatus();
        maybeAskNotificationPermission();
        showLineup();
        watchSync();
    }

    private void applySystemBarInsets() {
        if (Build.VERSION.SDK_INT < 35) return;
        View root = ((ViewGroup) findViewById(android.R.id.content)).getChildAt(0);
        final int baseLeft = root.getPaddingLeft();
        final int baseTop = root.getPaddingTop();
        final int baseRight = root.getPaddingRight();
        final int baseBottom = root.getPaddingBottom();

        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            android.graphics.Insets ime = insets.getInsets(WindowInsets.Type.ime());
            int bottom = Math.max(bars.bottom, ime.bottom);
            v.setPadding(baseLeft + bars.left, baseTop + bars.top,
                    baseRight + bars.right, baseBottom + bottom);
            if (ime.bottom > 0 && currentTab == 1) scrollChatToBottom();
            return insets;
        });
        root.requestApplyInsets();
    }

    public void onAnnouncementsClick(View view) { showLineup(); }
    public void onChatClick(View view) { showChat(); }
    public void onCalendarClick(View view) { showSchedule(); }

    private void setActiveTab(int tab) {
        currentTab = tab;
        stopSkeletons();

        for (int i = 0; i < navIcons.length; i++) {
            boolean active = i == tab;
            navIcons[i].setImageTintList(ColorStateList.valueOf(active ? ui.blue : ui.muted));
            navIcons[i].setBackgroundResource(active ? R.drawable.nav_pill : 0);
            navLabels[i].setTextColor(active ? ui.blue : ui.muted);
            navLabels[i].setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
        }

        chatInputBar.setVisibility(tab == 1 ? View.VISIBLE : View.GONE);
        if (tab != 1) stopThinkingAnimation();
        if (tab != 2) stopCountdown();

        swipeRefresh.setEnabled(tab == 0);
        updateStatus();
    }

    // =========================
    // SYNC / REFRESH
    // =========================

    private void refreshActiveRelease() {
        if (!isOnline) {
            ui.toast("You're offline — will sync when connected");
        }
        String tag = SyncState.getLastReleaseTag(this);
        String asset = SyncState.getActiveAssetName(this);
        if (!tag.isEmpty()) {
            SyncScheduler.syncRelease(getApplicationContext(), tag, asset, true);
        } else {
            SyncScheduler.syncNow(getApplicationContext(), true);
        }

        uiHandler.postDelayed(() -> {
            if (isFinishing()) return;
            swipeRefresh.setRefreshing(false);
            updateStatus();
        }, 10_000);
    }

    private LiveData<List<WorkInfo>> syncWork;
    private Observer<List<WorkInfo>> syncObserver;
    private String lastHandledSync = "";

    private void watchSync() {
        if (syncObserver != null) return;
        syncWork = WorkManager.getInstance(getApplicationContext())
                .getWorkInfosForUniqueWorkLiveData(SyncScheduler.ONE_TIME_WORK);
        syncObserver = infos -> {
            if (infos == null || infos.isEmpty() || isFinishing()) return;
            WorkInfo info = infos.get(0);
            WorkInfo.State state = info.getState();
            boolean retrying = state == WorkInfo.State.ENQUEUED && info.getRunAttemptCount() > 0;
            if (!state.isFinished() && !retrying) return;

            String key = info.getId() + ":" + state + ":" + info.getRunAttemptCount();
            if (key.equals(lastHandledSync)) return;
            lastHandledSync = key;

            swipeRefresh.setRefreshing(false);
            updateStatus();
            if (currentTab == 0) showLineup();
            if (calendarSyncEnabled()) syncAllToPhoneCalendar(false);
            else if (currentTab == 2) showSchedule();
        };
        syncWork.observeForever(syncObserver);
    }

    private void updateStatus() {
        long last = SyncState.getLastSyncTime(this);
        String error = SyncState.getLastError(this);
        boolean failed = isOnline && error != null;
        if (!isOnline) {
            statusText.setText("Offline");
        } else if (failed) {
            statusText.setText("Sync failed · tap");
        } else if (last == 0) {
            statusText.setText("Not synced yet");
        } else {
            String when = System.currentTimeMillis() - last < DateUtils.MINUTE_IN_MILLIS
                    ? "just now"
                    : relativeTime(last);
            statusText.setText("Synced " + when);
        }

        Drawable icon = getDrawable(R.drawable.ic_refresh);
        if (icon != null) {
            icon = icon.mutate();
            icon.setTint(failed ? getColor(R.color.cat_suspension) : ui.success);
            icon.setBounds(0, 0, ui.dp(12), ui.dp(12));
            statusText.setCompoundDrawables(icon, null, null, null);
        }
        statusText.setTextColor(failed ? getColor(R.color.cat_suspension) : ui.success);
        statusText.setBackgroundTintList(failed
                ? ColorStateList.valueOf(getColor(R.color.cat_suspension_bg)) : null);
    }

    private void showSyncProblem() {
        String error = SyncState.getLastError(this);
        String e = error == null ? "" : error;
        String hint;
        if (e.contains("rate limit")) {
            hint = "GitHub API rate limit was reached. Try again later; cached seasons still work offline.";
        } else if (e.startsWith("Network")) {
            hint = "Couldn't reach GitHub Releases for "
                    + SeasonalReleaseClient.REPO_OWNER + "/" + SeasonalReleaseClient.REPO_NAME + ".";
        } else {
            hint = "Something went wrong while syncing the seasonal release.";
        }

        new AlertDialog.Builder(this)
                .setTitle("Couldn't sync")
                .setMessage(hint + "\n\nDetails: " + e)
                .setPositiveButton("Try again", (d, w) -> {
                    swipeRefresh.setRefreshing(true);
                    refreshActiveRelease();
                })
                .setNegativeButton("Close", null)
                .show();
    }

    // =========================
    // LINEUP TAB
    // =========================

    private void showLineup() {
        setActiveTab(0);
        contentContainer.removeAllViews();

        addText("Seasonal Isekai,\nall in one place.", 26, ui.dark, true, 0, 14);

        // Active Season Hero Card + Season/Year Picker trigger
        LinearLayout hero = ui.card();
        hero.setBackground(ui.roundDrawable(ui.blue, 20));
        hero.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(16));

        LinearLayout heroTop = ui.row();
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        String activeTitle = SyncState.getActiveSeasonTitle(this);
        if (activeTitle.isEmpty()) activeTitle = "Latest Season";
        TextView heroEyebrow = ui.text("SEASONAL LINEUP", 10, 0xFFDCE4FF, true);
        heroTop.addView(heroEyebrow, new LinearLayout.LayoutParams(0, -2, 1));

        TextView pickerBtn = ui.text("Switch season ▾", 11, ui.blue, true);
        pickerBtn.setBackground(ui.roundDrawable(UiKit.WHITE, 14));
        pickerBtn.setPadding(ui.dp(10), ui.dp(5), ui.dp(10), ui.dp(5));
        pickerBtn.setOnClickListener(v -> openSeasonPicker());
        heroTop.addView(pickerBtn);
        hero.addView(heroTop);

        TextView heroTitle = ui.text(activeTitle, 20, UiKit.WHITE, true);
        LinearLayout.LayoutParams htp = ui.params(-1, -2);
        htp.topMargin = ui.dp(6);
        hero.addView(heroTitle, htp);

        TextView heroCaption = ui.text("Pull down to fetch the latest GitHub Release.",
                12, 0xFFE5EAFF, false);
        LinearLayout.LayoutParams hcp = ui.params(-1, -2);
        hcp.topMargin = ui.dp(6);
        hero.addView(heroCaption, hcp);

        ui.addView(contentContainer, hero, 0, 14);

        // Search box
        EditText search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(14);
        search.setTextColor(ui.dark);
        search.setHintTextColor(ui.muted);
        search.setHint("Search titles, studios, genres…");
        search.setText(currentQuery);
        search.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search, 0, 0, 0);
        search.setPadding(ui.dp(12), 0, ui.dp(16), 0);
        search.setBackgroundResource(R.drawable.search_background);
        contentContainer.addView(search, ui.params(-1, 48));

        // Filter chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = ui.row();
        chipScroll.addView(chipRow);
        LinearLayout.LayoutParams csp = ui.params(-1, -2);
        csp.topMargin = ui.dp(12);
        contentContainer.addView(chipScroll, csp);

        TextView listHeader = ui.text("Lineup", 17, ui.dark, true);
        LinearLayout.LayoutParams lhp = ui.params(-1, -2);
        lhp.topMargin = ui.dp(18);
        lhp.bottomMargin = ui.dp(10);
        contentContainer.addView(listHeader, lhp);

        LinearLayout list = ui.column();
        contentContainer.addView(list, ui.params(-1, -2));

        Runnable renderChips = new Runnable() {
            @Override
            public void run() {
                chipRow.removeAllViews();
                for (Filter f : Filter.values()) {
                    boolean active = f == currentFilter;
                    TextView chip = ui.text(f.label, 12, active ? UiKit.WHITE : ui.blue, true);
                    chip.setPadding(ui.dp(14), ui.dp(7), ui.dp(14), ui.dp(7));
                    if (active) chip.setBackground(ui.roundDrawable(ui.blue, 20));
                    else chip.setBackgroundResource(R.drawable.suggestion_pill);
                    Runnable self = this;
                    chip.setOnClickListener(v -> {
                        currentFilter = f;
                        self.run();
                        loadLineupInto(list, heroTitle, heroCaption);
                    });
                    LinearLayout.LayoutParams cp = ui.params(-2, -2);
                    cp.rightMargin = ui.dp(8);
                    chipRow.addView(chip, cp);
                }
            }
        };
        renderChips.run();

        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s.toString().trim();
                loadLineupInto(list, heroTitle, heroCaption);
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadLineupInto(list, heroTitle, heroCaption);
    }

    private void openSeasonPicker() {
        SeasonPickerDialog.show(ui, animeRepository, executor,
                new SeasonPickerDialog.OnSelectionListener() {
                    @Override
                    public void onCachedSeasonSelected(String seasonSlug, String title) {
                        SyncState.setActiveSelection(
                                MainActivity.this,
                                SyncState.getLastReleaseTag(MainActivity.this),
                                seasonSlug,
                                title,
                                SyncState.getActiveAssetName(MainActivity.this)
                        );
                        showLineup();
                    }

                    @Override
                    public void onRemoteReleaseRequested(String releaseTag, String assetName) {
                        ui.toast("Syncing " + assetName + "…");
                        swipeRefresh.setRefreshing(true);
                        SyncScheduler.syncRelease(getApplicationContext(), releaseTag, assetName, true);
                    }
                });
    }

    private void loadLineupInto(LinearLayout list, TextView heroTitle, TextView heroCaption) {
        final String query = currentQuery;
        final Filter filter = currentFilter;

        showSkeletons(list);
        executor.execute(() -> {
            String slug = SyncState.getActiveSeasonSlug(this);
            if (slug.isEmpty()) {
                List<String> cached = animeRepository.getCachedSeasonSlugs();
                if (!cached.isEmpty()) slug = cached.get(0);
            }
            List<AnimeEntity> seasonAll = animeRepository.getBySeason(slug);
            List<AnimeEntity> raw = query.isEmpty()
                    ? seasonAll
                    : animeRepository.search(query, slug);

            List<AnimeEntity> filtered = new ArrayList<>();
            for (AnimeEntity a : raw) {
                if (filter.matches(a)) filtered.add(a);
            }

            int total = seasonAll.size();
            int sequels = 0;
            for (AnimeEntity a : seasonAll) {
                if (AnimeRepository.isContinuation(a)) sequels++;
            }
            int brandNew = total - sequels;
            String resolvedTitle = SyncState.getActiveSeasonTitle(this);
            if (resolvedTitle.isEmpty() && !slug.isEmpty()) {
                resolvedTitle = SeasonPickerDialog.formatSlugTitle(slug);
            }
            final String finalTitle = resolvedTitle.isEmpty() ? "Seasonal Isekai" : resolvedTitle;
            final String finalCaption = total == 0
                    ? "Pull down to download the latest seasonal release."
                    : total + " entries  •  " + brandNew + " brand-new  •  " + sequels + " sequels/related";

            uiHandler.postDelayed(() -> {
                if (isFinishing() || currentTab != 0) return;
                stopSkeletons();
                heroTitle.setText(finalTitle);
                heroCaption.setText(finalCaption);
                list.removeAllViews();

                if (filtered.isEmpty()) {
                    String title = total == 0 ? "No seasonal list cached" : "No matching anime";
                    String hint = total == 0
                            ? "Pull down to fetch the latest GitHub Release or tap Switch season."
                            : "Try another keyword or clear the active filter chip.";
                    list.addView(emptyState(title, hint));
                } else {
                    int i = 0;
                    for (AnimeEntity item : filtered) {
                        View card = AnimeCardBinder.buildCard(ui, item);
                        ui.addView(list, card, 0, 12);
                        if (i < 12) ui.animateIn(card, i * 35L);
                        i++;
                    }
                }
            }, 180);
        });
    }

    // =========================
    // ASK AI TAB (RETARGETED)
    // =========================

    private static final String[] SUGGESTIONS = {
            "What airs on Fridays?",
            "Any reverse isekai?",
            "Top rated this season",
            "Which shows are sequels?",
            "Any VRMMO trapped shows?",
            "Any movies or OVAs?",
            "Overview of this season"
    };

    private final List<ChatMessage> chatHistory = new ArrayList<>();
    private LinearLayout messageList;
    private View suggestionBlock;
    private final List<ObjectAnimator> thinkingAnimators = new ArrayList<>();
    private boolean botBusy = false;

    private void showChat() {
        setActiveTab(1);
        contentContainer.removeAllViews();

        LinearLayout header = ui.row();
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView icon = ui.text("✦", 18, UiKit.WHITE, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackgroundResource(R.drawable.bot_avatar_background);
        header.addView(icon, ui.params(40, 40));

        LinearLayout titleBlock = ui.column();
        titleBlock.setPadding(ui.dp(12), 0, 0, 0);
        titleBlock.addView(ui.text("Darudere Assistant", 15, ui.dark, true));
        TextView status = ui.text(
                isOnline && CloudAIAdapter.hasApiKey()
                        ? "●  Online + offline anime Q&A"
                        : "●  Offline — searching cached lineup",
                11, isOnline ? ui.success : getColor(R.color.cat_exam), true);
        LinearLayout.LayoutParams sp = ui.params(-2, -2);
        sp.topMargin = ui.dp(4);
        titleBlock.addView(status, sp);
        header.addView(titleBlock, new LinearLayout.LayoutParams(0, -2, 1));

        TextView sourcesBtn = ui.text("Sources ▾", 12, ui.blue, true);
        sourcesBtn.setBackgroundResource(R.drawable.suggestion_pill);
        sourcesBtn.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        header.addView(sourcesBtn);
        ui.addView(contentContainer, header, 0, 12);

        LinearLayout sourcesPanel = buildSourcesPanel();
        sourcesPanel.setVisibility(View.GONE);
        ui.addView(contentContainer, sourcesPanel, 0, 16);

        sourcesBtn.setOnClickListener(v -> {
            boolean open = sourcesPanel.getVisibility() == View.VISIBLE;
            sourcesBtn.setText(open ? "Sources ▾" : "Sources ▴");
            if (open) sourcesPanel.setVisibility(View.GONE);
            else {
                sourcesPanel.setVisibility(View.VISIBLE);
                ui.animateIn(sourcesPanel, 0);
            }
        });

        messageList = ui.column();
        contentContainer.addView(messageList, ui.params(-1, -2));

        if (chatHistory.isEmpty()) {
            chatHistory.add(new ChatMessage(
                    "Yo! Ask me about the synced isekai lineup — airing days, sequels/prequels, reverse isekai, VRMMO titles, or top-rated shows.",
                    ChatMessage.Sender.BOT));
        }
        boolean userAsked = false;
        for (ChatMessage m : chatHistory) {
            messageList.addView(buildMessageView(m));
            if (m.isUser()) userAsked = true;
        }

        suggestionBlock = null;
        if (!userAsked) {
            LinearLayout block = ui.column();
            block.addView(ui.text("TRY ASKING", 10, ui.muted, true));

            HorizontalScrollView pillScroll = new HorizontalScrollView(this);
            pillScroll.setHorizontalScrollBarEnabled(false);
            LinearLayout pills = ui.row();
            for (String s : SUGGESTIONS) {
                TextView pill = ui.text(s, 13, ui.blue, true);
                pill.setBackgroundResource(R.drawable.suggestion_pill);
                pill.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
                pill.setOnClickListener(v -> sendChatMessage(s));
                LinearLayout.LayoutParams pp = ui.params(-2, -2);
                pp.rightMargin = ui.dp(8);
                pills.addView(pill, pp);
            }
            pillScroll.addView(pills);
            LinearLayout.LayoutParams psp = ui.params(-1, -2);
            psp.topMargin = ui.dp(8);
            block.addView(pillScroll, psp);

            LinearLayout.LayoutParams bp = ui.params(-1, -2);
            bp.topMargin = ui.dp(8);
            contentContainer.addView(block, bp);
            suggestionBlock = block;
        }

        chatSend.setOnClickListener(v -> {
            String q = chatInput.getText().toString().trim();
            if (!q.isEmpty()) {
                chatInput.setText("");
                sendChatMessage(q);
            }
        });
        chatInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                chatSend.performClick();
                return true;
            }
            return false;
        });

        scrollChatToBottom();
    }

    private LinearLayout buildSourcesPanel() {
        LinearLayout panel = ui.card();
        panel.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        panel.addView(ui.text("DATA SOURCES", 10, ui.blue, true));

        String[][] sources = {
                {"M", "MyAnimeList (Jikan v4)", "MAL IDs, scores, studios & broadcast days", "https://myanimelist.net"},
                {"A", "AniList GraphQL", "Reverse Isekai tags, relations & next airing times", "https://anilist.co"},
                {"G", "GitHub Releases", "Airless-KV/isekai-darudere seasonal JSON lists",
                        "https://github.com/Airless-KV/isekai-darudere/releases"}
        };
        for (String[] s : sources) {
            LinearLayout card = ui.row();
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.source_card_background);
            card.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));

            TextView badge = ui.text(s[0], 14, ui.blue, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(ui.roundDrawable(ui.pale, 10));
            card.addView(badge, ui.params(36, 36));

            LinearLayout info = ui.column();
            info.setPadding(ui.dp(10), 0, ui.dp(8), 0);
            info.addView(ui.text(s[1], 13, ui.dark, true));
            info.addView(ui.text(s[2], 11, ui.muted, false));
            card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(ui.text("↗", 14, ui.blue, true));
            card.setOnClickListener(v -> ui.openUrl(s[3]));
            ui.addView(panel, card, 8, 0);
        }
        return panel;
    }

    private void sendChatMessage(String question) {
        if (botBusy) return;
        botBusy = true;
        hideSuggestions();

        List<LocalNanoAIEngine.Turn> history = new ArrayList<>();
        for (int i = 1; i < chatHistory.size(); i++) {
            ChatMessage m = chatHistory.get(i);
            if (!m.isThinking()) history.add(new LocalNanoAIEngine.Turn(m.isUser(), m.getText()));
        }

        ChatMessage userMsg = new ChatMessage(question, ChatMessage.Sender.USER);
        chatHistory.add(userMsg);
        appendIfVisible(userMsg);

        ChatMessage thinking = ChatMessage.thinking();
        chatHistory.add(thinking);
        appendIfVisible(thinking);

        final long askedAt = System.currentTimeMillis();
        chatExecutor.execute(() -> {
            ChatMessage built;
            try {
                String slug = SyncState.getActiveSeasonSlug(this);
                List<AnimeEntity> entries = animeRepository.getBySeason(slug);
                if (entries.isEmpty()) entries = animeRepository.getAll();
                LocalNanoAIEngine.NanoAIResult result =
                        nanoAIEngine.processHybridQuery(question, entries, cloudAdapter, history);

                List<ChatMessage.Source> sources = new ArrayList<>();
                for (AnimeEntity a : result.sources) {
                    String sub = a.isekaiTypeLabel()
                            + (a.format != null && !a.format.isEmpty() ? " · " + a.format : "")
                            + (a.score != null ? " · ★ " + a.score : "");
                    sources.add(new ChatMessage.Source(a.displayTitle(), sub, a.primaryUrl()));
                }
                String text = result.answer;
                if (result.isOfflineAnswer && (!cloudAdapter.isOnline() || !CloudAIAdapter.hasApiKey())) {
                    text = "*Offline answer*\n" + text;
                }
                built = new ChatMessage(text, ChatMessage.Sender.BOT, sources);
            } catch (Exception e) {
                Log.e("IsekaiDarudere", "Chat answer failed", e);
                built = new ChatMessage("Sorry, something went wrong while answering. Please try again.",
                        ChatMessage.Sender.BOT);
            }
            final ChatMessage answer = built;

            uiHandler.postDelayed(() -> {
                if (isFinishing()) return;
                chatHistory.remove(thinking);
                chatHistory.add(answer);
                stopThinkingAnimation();
                if (messageList != null && messageList.isShown()) {
                    int last = messageList.getChildCount() - 1;
                    if (last >= 0) messageList.removeViewAt(last);
                    View v = buildMessageView(answer);
                    messageList.addView(v);
                    ui.animateIn(v, 0);
                    scrollChatToBottom();
                }
                botBusy = false;
            }, Math.max(0, 500 - (System.currentTimeMillis() - askedAt)));
        });
    }

    private void hideSuggestions() {
        if (suggestionBlock == null) return;
        View block = suggestionBlock;
        suggestionBlock = null;
        block.animate().alpha(0f).setDuration(150)
                .withEndAction(() -> block.setVisibility(View.GONE));
    }

    private void appendIfVisible(ChatMessage m) {
        if (messageList != null && messageList.isShown()) {
            View v = buildMessageView(m);
            messageList.addView(v);
            ui.animateIn(v, 0);
            scrollChatToBottom();
        }
    }

    private View buildMessageView(ChatMessage m) {
        LinearLayout wrapper = ui.row();
        wrapper.setGravity(m.isUser() ? Gravity.END : Gravity.START);
        LinearLayout.LayoutParams wp = ui.params(-1, -2);
        wp.bottomMargin = ui.dp(12);
        wrapper.setLayoutParams(wp);

        int maxWidth = (int) (getResources().getDisplayMetrics().widthPixels * 0.78f);

        if (m.isUser()) {
            TextView bubble = ui.text(m.getText(), 14, UiKit.WHITE, false);
            bubble.setBackgroundResource(R.drawable.chat_bubble_user);
            bubble.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
            bubble.setMaxWidth(maxWidth);
            bubble.setLineSpacing(ui.dp(2), 1f);
            wrapper.addView(bubble, ui.params(-2, -2));
            return wrapper;
        }

        TextView avatar = ui.text("✦", 12, UiKit.WHITE, true);
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackgroundResource(R.drawable.bot_avatar_background);
        LinearLayout.LayoutParams ap = ui.params(28, 28);
        ap.rightMargin = ui.dp(8);
        wrapper.addView(avatar, ap);

        LinearLayout bubble = ui.column();
        bubble.setBackgroundResource(R.drawable.chat_bubble_bot);
        bubble.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));

        if (m.isThinking()) {
            bubble.addView(typingDots());
        } else {
            TextView body = ui.text(MarkdownFormatter.format(m.getText()), 14, ui.body, false);
            body.setLineSpacing(ui.dp(2), 1f);
            body.setMaxWidth(maxWidth - ui.dp(64));
            bubble.addView(body);

            if (m.hasSources()) {
                TextView label = ui.text("MENTIONED ANIME", 9, ui.muted, true);
                LinearLayout.LayoutParams lp = ui.params(-2, -2);
                lp.topMargin = ui.dp(12);
                bubble.addView(label, lp);
                for (ChatMessage.Source s : m.getSources()) {
                    bubble.addView(buildSourceCard(s, maxWidth - ui.dp(64)));
                }
            }
        }

        wrapper.addView(bubble, new LinearLayout.LayoutParams(-2, -2));
        return wrapper;
    }

    private View typingDots() {
        stopThinkingAnimation();
        LinearLayout dots = ui.row();
        dots.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.BOTTOM);
        dots.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(4));
        dots.setClipChildren(false);
        dots.setClipToPadding(false);
        dots.setMinimumWidth(ui.dp(44));

        for (int i = 0; i < 3; i++) {
            View dot = new View(this);
            dot.setBackground(ui.roundDrawable(ui.muted, 4));
            LinearLayout.LayoutParams p = ui.params(8, 8);
            if (i > 0) p.leftMargin = ui.dp(6);
            dots.addView(dot, p);

            ObjectAnimator bounce = ObjectAnimator.ofPropertyValuesHolder(dot,
                    android.animation.PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, 0f, -ui.dp(5)),
                    android.animation.PropertyValuesHolder.ofFloat(View.ALPHA, 0.4f, 1f));
            bounce.setDuration(350);
            bounce.setRepeatMode(ValueAnimator.REVERSE);
            bounce.setRepeatCount(ValueAnimator.INFINITE);
            bounce.setInterpolator(new AccelerateDecelerateInterpolator());
            bounce.setStartDelay(i * 130L);
            dot.setAlpha(0.4f);
            bounce.start();
            thinkingAnimators.add(bounce);
        }
        dots.setLayoutParams(new LinearLayout.LayoutParams(-2, ui.dp(20)));
        return dots;
    }

    private void stopThinkingAnimation() {
        for (ObjectAnimator a : thinkingAnimators) a.cancel();
        thinkingAnimators.clear();
    }

    private View buildSourceCard(ChatMessage.Source s, int width) {
        LinearLayout card = ui.row();
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.source_card_background);
        card.setPadding(ui.dp(10), ui.dp(8), ui.dp(10), ui.dp(8));

        LinearLayout info = ui.column();
        info.addView(ui.text(s.getTitle(), 12, ui.dark, true));
        if (s.getSubtitle() != null && !s.getSubtitle().isEmpty()) {
            info.addView(ui.text(s.getSubtitle(), 10, ui.muted, false));
        }
        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        card.addView(ui.text("↗", 14, ui.blue, true));
        card.setOnClickListener(v -> ui.openUrl(s.getUrl()));

        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(width, -2);
        cp.topMargin = ui.dp(8);
        card.setLayoutParams(cp);
        return card;
    }

    private void scrollChatToBottom() {
        contentScroll.post(() -> contentScroll.fullScroll(View.FOCUS_DOWN));
    }

    // =========================
    // SCHEDULE TAB
    // =========================

    private Runnable countdownTicker;

    private List<AnimeSchedule.ScheduledAnime> loadUpcomingItems() {
        long now = System.currentTimeMillis();
        String slug = SyncState.getActiveSeasonSlug(this);
        List<AnimeEntity> source = slug.isEmpty()
                ? animeRepository.getWithSchedule()
                : animeRepository.getBySeason(slug);
        List<AnimeSchedule.ScheduledAnime> items = new ArrayList<>();
        for (AnimeEntity a : source) {
            AnimeSchedule.ScheduledAnime item = AnimeSchedule.extractUpcoming(a, now);
            if (item != null) items.add(item);
        }
        items.sort((x, y) -> Long.compare(x.eventMillis, y.eventMillis));
        return items;
    }

    private void showSchedule() {
        setActiveTab(2);
        contentContainer.removeAllViews();

        addText("AIRING SCHEDULE", 11, ui.blue, true, 0, 8);
        addText("Premieres & episodes.", 26, ui.dark, true, 0, 4);
        addText("Upcoming premieres and next airing episodes from your synced list.",
                13, ui.muted, false, 0, 16);

        LinearLayout countdownHolder = ui.column();
        contentContainer.addView(countdownHolder, ui.params(-1, -2));

        // Phone calendar sync toggle
        LinearLayout syncRow = ui.card();
        syncRow.setOrientation(LinearLayout.HORIZONTAL);
        syncRow.setGravity(Gravity.CENTER_VERTICAL);
        syncRow.setPadding(ui.dp(16), ui.dp(12), ui.dp(12), ui.dp(12));

        TextView calIcon = ui.text("📅", 18, ui.dark, false);
        calIcon.setGravity(Gravity.CENTER);
        calIcon.setBackground(ui.roundDrawable(ui.pale, 12));
        syncRow.addView(calIcon, ui.params(40, 40));

        LinearLayout syncText = ui.column();
        syncText.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        syncText.addView(ui.text("Sync premieres to phone calendar", 14, ui.dark, true));
        TextView syncSub = ui.text(calendarSyncEnabled()
                        ? "On • upcoming dates are added automatically"
                        : "Adds premiere dates to Google Calendar",
                11, ui.muted, false);
        LinearLayout.LayoutParams ssp = ui.params(-2, -2);
        ssp.topMargin = ui.dp(4);
        syncText.addView(syncSub, ssp);
        syncRow.addView(syncText, new LinearLayout.LayoutParams(0, -2, 1));

        Switch syncSwitch = new Switch(this);
        syncSwitch.setChecked(calendarSyncEnabled());
        syncSwitch.setContentDescription("Sync premieres to phone calendar");
        syncSwitch.setOnCheckedChangeListener((b, checked) -> {
            if (checked && !hasCalendarPermission()) {
                b.setChecked(false);
                requestPermissions(new String[]{
                        android.Manifest.permission.READ_CALENDAR,
                        android.Manifest.permission.WRITE_CALENDAR}, REQ_CALENDAR);
                return;
            }
            prefs.edit().putBoolean(KEY_CAL_SYNC, checked).apply();
            if (checked) syncAllToPhoneCalendar(true);
            else showSchedule();
        });
        syncRow.addView(syncSwitch);
        ui.addView(contentContainer, syncRow, 0, 20);

        TextView listLabel = ui.text("Coming up", 18, ui.dark, true);
        LinearLayout.LayoutParams llp = ui.params(-1, -2);
        llp.bottomMargin = ui.dp(12);
        contentContainer.addView(listLabel, llp);

        LinearLayout list = ui.column();
        contentContainer.addView(list, ui.params(-1, -2));
        showSkeletons(list);

        executor.execute(() -> {
            List<AnimeSchedule.ScheduledAnime> items = loadUpcomingItems();
            Set<String> synced = syncedIds(items);

            uiHandler.postDelayed(() -> {
                if (isFinishing() || currentTab != 2) return;
                stopSkeletons();
                list.removeAllViews();
                renderCountdown(countdownHolder, items);

                if (items.isEmpty()) {
                    list.addView(emptyState("No upcoming dates",
                            "Switch to a current/upcoming season or pull to refresh."));
                    return;
                }
                int i = 0;
                for (AnimeSchedule.ScheduledAnime item : items) {
                    View row = buildScheduleRow(item, synced.contains(item.id));
                    ui.addView(list, row, 0, 12);
                    if (i < 12) ui.animateIn(row, i * 35L);
                    i++;
                }
            }, 180);
        });
    }

    private void renderCountdown(LinearLayout holder, List<AnimeSchedule.ScheduledAnime> items) {
        stopCountdown();
        holder.removeAllViews();

        LinearLayout card = ui.column();
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF4A6FF0, 0xFF1E3790});
        bg.setCornerRadius(ui.dp(20));
        card.setBackground(bg);
        card.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(20));

        card.addView(ui.text("NEXT PREMIERE / AIRING", 10, 0xFFDCE4FF, true));

        if (items.isEmpty()) {
            TextView none = ui.text("No upcoming premieres in this list", 17, UiKit.WHITE, true);
            LinearLayout.LayoutParams p = ui.params(-1, -2);
            p.topMargin = ui.dp(8);
            card.addView(none, p);
            card.addView(ui.text("Select an active season on the Lineup tab to see its airing countdown.",
                    12, 0xFFE5EAFF, false));
            ui.addView(holder, card, 0, 16);
            return;
        }

        final AnimeSchedule.ScheduledAnime target = items.get(0);
        String headline = target.isNextEpisode && target.nextEpisode != null
                ? target.title + " (Ep " + target.nextEpisode + ")"
                : target.title;
        TextView title = ui.text(headline, 16, UiKit.WHITE, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = ui.params(-1, -2);
        tp.topMargin = ui.dp(8);
        card.addView(title, tp);

        String sub = dateLabel(target)
                + (!target.studio.isEmpty() ? "  •  " + target.studio : "");
        TextView when = ui.text(sub, 12, 0xFFE5EAFF, false);
        LinearLayout.LayoutParams wp = ui.params(-1, -2);
        wp.topMargin = ui.dp(4);
        card.addView(when, wp);

        LinearLayout boxes = ui.row();
        LinearLayout.LayoutParams bp = ui.params(-1, -2);
        bp.topMargin = ui.dp(16);
        card.addView(boxes, bp);

        TextView[] values = new TextView[3];
        String[] units = {"DAYS", "HOURS", "MINS"};
        for (int i = 0; i < 3; i++) {
            LinearLayout box = ui.column();
            box.setGravity(Gravity.CENTER_HORIZONTAL);
            box.setBackground(ui.roundDrawable(0x26FFFFFF, 14));
            box.setPadding(0, ui.dp(12), 0, ui.dp(12));
            values[i] = ui.text("0", 24, UiKit.WHITE, true);
            values[i].setGravity(Gravity.CENTER);
            box.addView(values[i]);
            TextView unit = ui.text(units[i], 10, 0xFFDCE4FF, true);
            unit.setGravity(Gravity.CENTER);
            box.addView(unit);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) lp.leftMargin = ui.dp(8);
            boxes.addView(box, lp);
        }

        card.setOnClickListener(v -> ui.openUrl(target.url));
        countdownTicker = new Runnable() {
            @Override
            public void run() {
                long left = Math.max(0L, target.eventMillis - System.currentTimeMillis());
                values[0].setText(String.valueOf(left / DateUtils.DAY_IN_MILLIS));
                values[1].setText(String.valueOf((left / DateUtils.HOUR_IN_MILLIS) % 24));
                values[2].setText(String.valueOf((left / DateUtils.MINUTE_IN_MILLIS) % 60));
                uiHandler.postDelayed(this, 30_000);
            }
        };
        countdownTicker.run();

        ui.addView(holder, card, 0, 16);
        ui.animateIn(card, 0);
    }

    private void stopCountdown() {
        if (countdownTicker != null) {
            uiHandler.removeCallbacks(countdownTicker);
            countdownTicker = null;
        }
    }

    private View buildScheduleRow(AnimeSchedule.ScheduledAnime item, boolean inCalendar) {
        LinearLayout card = ui.card();
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));

        int fg = getColor(item.isNextEpisode ? R.color.cat_scholarship : R.color.cat_general);
        int bgc = getColor(item.isNextEpisode ? R.color.cat_scholarship_bg : R.color.cat_general_bg);

        LinearLayout date = ui.column();
        date.setGravity(Gravity.CENTER);
        date.setBackground(ui.roundDrawable(bgc, 12));
        String[] mon = {"JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"};
        date.addView(ui.text(mon[item.m], 10, fg, true));
        TextView dayText = ui.text(String.valueOf(item.d), 20, fg, true);
        dayText.setIncludeFontPadding(false);
        date.addView(dayText);
        card.addView(date, ui.params(56, 56));

        LinearLayout info = ui.column();
        info.setPadding(ui.dp(12), 0, ui.dp(8), 0);
        TextView title = ui.text(item.title, 14, ui.dark, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        info.addView(title);

        String label = item.isNextEpisode && item.nextEpisode != null
                ? "Ep " + item.nextEpisode + " • " + untilLabel(item)
                : "Premiere • " + untilLabel(item);
        if (!item.broadcastDay.isEmpty()) label += " (" + item.broadcastDay + ")";
        TextView sub = ui.text(label, 11, ui.muted, false);
        LinearLayout.LayoutParams sp = ui.params(-2, -2);
        sp.topMargin = ui.dp(4);
        info.addView(sub, sp);

        String tagText = item.isekaiType.toUpperCase(Locale.ROOT) + "  •  " + item.format;
        TextView tag = ui.text(tagText, 9, fg, true);
        LinearLayout.LayoutParams tgp = ui.params(-2, -2);
        tgp.topMargin = ui.dp(4);
        info.addView(tag, tgp);

        card.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

        TextView add = ui.text(inCalendar ? "✓" : "＋", 16,
                inCalendar ? ui.success : ui.blue, true);
        add.setGravity(Gravity.CENTER);
        add.setBackground(ui.roundDrawable(
                inCalendar ? getColor(R.color.soft_green) : ui.pale, 20));
        add.setOnClickListener(v -> {
            if (hasCalendarPermission()) {
                executor.execute(() -> {
                    boolean ok = upsertPhoneEvent(item);
                    runOnUiThread(() -> {
                        ui.toast(ok ? "Added to calendar" : "No writable calendar found");
                        if (ok) {
                            add.setText("✓");
                            add.setTextColor(ui.success);
                            add.setBackground(ui.roundDrawable(getColor(R.color.soft_green), 20));
                        }
                    });
                });
            } else {
                openCalendarInsert(item);
            }
        });
        card.addView(add, ui.params(40, 40));
        card.setOnClickListener(v -> ui.openUrl(item.url));
        return card;
    }

    private String dateLabel(AnimeSchedule.ScheduledAnime item) {
        String[] mon = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
        return mon[item.m] + " " + item.d + ", " + item.y;
    }

    private String untilLabel(AnimeSchedule.ScheduledAnime item) {
        long today = AnimeSchedule.todayMillis();
        long days = Math.round((item.startDayMillis() - today) / (double) DateUtils.DAY_IN_MILLIS);
        if (days <= 0) return "Today";
        if (days == 1) return "Tomorrow";
        return "in " + days + " days";
    }

    // =========================
    // PHONE CALENDAR SYNC
    // =========================

    private boolean calendarSyncEnabled() {
        return prefs.getBoolean(KEY_CAL_SYNC, false) && hasCalendarPermission();
    }

    private boolean hasCalendarPermission() {
        return checkSelfPermission(android.Manifest.permission.WRITE_CALENDAR)
                == PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(android.Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_NOTIFICATIONS) {
            if (IsekaiNotifications.hasPermission(this)) {
                ui.toast("Notifications enabled for seasonal drops & premieres");
            }
            return;
        }
        if (requestCode != REQ_CALENDAR) return;
        if (hasCalendarPermission()) {
            prefs.edit().putBoolean(KEY_CAL_SYNC, true).apply();
            syncAllToPhoneCalendar(true);
        } else {
            ui.toast("Calendar permission denied. You can still add dates one by one.");
            if (currentTab == 2) showSchedule();
        }
    }

    private void syncAllToPhoneCalendar(boolean showResult) {
        if (!calendarSyncEnabled()) return;
        executor.execute(() -> {
            int added = 0;
            for (AnimeSchedule.ScheduledAnime item : loadUpcomingItems()) {
                boolean isNew = !prefs.contains(KEY_CAL_EVENT_PREFIX + item.id);
                if (upsertPhoneEvent(item) && isNew) added++;
            }
            final int count = added;
            runOnUiThread(() -> {
                if (showResult) {
                    ui.toast(count == 0 ? "Calendar is up to date"
                            : "Added " + count + (count == 1 ? " anime" : " anime") + " to calendar");
                }
                if (currentTab == 2) showSchedule();
            });
        });
    }

    private boolean upsertPhoneEvent(AnimeSchedule.ScheduledAnime item) {
        try {
            long calendarId = findWritableCalendarId();
            if (calendarId < 0) return false;

            ContentValues v = new ContentValues();
            v.put(CalendarContract.Events.CALENDAR_ID, calendarId);
            v.put(CalendarContract.Events.TITLE, item.title + " (" + item.format + ")");
            v.put(CalendarContract.Events.DESCRIPTION,
                    item.isekaiType + (item.url.isEmpty() ? "" : "\n" + item.url)
                            + "\n\nAdded by Isekai Darudere");
            v.put(CalendarContract.Events.ALL_DAY, 1);
            v.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC");
            v.put(CalendarContract.Events.DTSTART, AnimeSchedule.utcMillis(item.y, item.m, item.d));
            v.put(CalendarContract.Events.DTEND,
                    AnimeSchedule.utcMillis(item.y, item.m, item.d) + DateUtils.DAY_IN_MILLIS);

            String key = KEY_CAL_EVENT_PREFIX + item.id;
            long existing = prefs.getLong(key, -1);
            if (existing >= 0 && phoneEventExists(existing)) {
                getContentResolver().update(
                        ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, existing),
                        v, null, null);
                return true;
            }

            Uri uri = getContentResolver().insert(CalendarContract.Events.CONTENT_URI, v);
            if (uri == null) return false;
            prefs.edit().putLong(key, ContentUris.parseId(uri)).apply();
            return true;
        } catch (SecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private boolean phoneEventExists(long eventId) {
        try (Cursor c = getContentResolver().query(
                CalendarContract.Events.CONTENT_URI,
                new String[]{CalendarContract.Events._ID},
                CalendarContract.Events._ID + "=? AND " + CalendarContract.Events.DELETED + "=0",
                new String[]{String.valueOf(eventId)}, null)) {
            return c != null && c.moveToFirst();
        } catch (SecurityException e) {
            return false;
        }
    }

    private long findWritableCalendarId() {
        String[] proj = {CalendarContract.Calendars._ID, CalendarContract.Calendars.IS_PRIMARY};
        String sel = CalendarContract.Calendars.VISIBLE + "=1 AND "
                + CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + ">="
                + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR;
        long fallback = -1;
        try (Cursor c = getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, proj, sel, null, null)) {
            if (c == null) return -1;
            while (c.moveToNext()) {
                long id = c.getLong(0);
                if (c.getInt(1) == 1) return id;
                if (fallback < 0) fallback = id;
            }
        } catch (SecurityException e) {
            return -1;
        }
        return fallback;
    }

    private Set<String> syncedIds(List<AnimeSchedule.ScheduledAnime> items) {
        Set<String> out = new HashSet<>();
        if (!hasCalendarPermission()) return out;
        for (AnimeSchedule.ScheduledAnime it : items) {
            long id = prefs.getLong(KEY_CAL_EVENT_PREFIX + it.id, -1);
            if (id >= 0 && phoneEventExists(id)) out.add(it.id);
        }
        return out;
    }

    private void openCalendarInsert(AnimeSchedule.ScheduledAnime item) {
        try {
            Intent i = new Intent(Intent.ACTION_INSERT)
                    .setData(CalendarContract.Events.CONTENT_URI)
                    .putExtra(CalendarContract.Events.TITLE, item.title)
                    .putExtra(CalendarContract.Events.DESCRIPTION, item.url)
                    .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, item.startDayMillis())
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME,
                            item.endDayMillisExclusive() - 1);
            startActivity(i);
        } catch (Exception e) {
            ui.toast("No calendar app found on this phone");
        }
    }

    // =========================
    // NETWORK & NOTIFICATIONS
    // =========================

    private TextView offlineBanner;
    private boolean isOnline = true;
    private ConnectivityManager connectivity;
    private ConnectivityManager.NetworkCallback networkCallback;

    private void startNetworkWatch() {
        offlineBanner = findViewById(R.id.offlineBanner);
        connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity == null) return;

        isOnline = checkOnline();
        if (!isOnline) showOfflineBanner();

        networkCallback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
                boolean ok = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                runOnUiThread(() -> setOnline(ok));
            }

            @Override
            public void onLost(Network network) {
                runOnUiThread(() -> setOnline(checkOnline()));
            }
        };
        try {
            connectivity.registerDefaultNetworkCallback(networkCallback);
        } catch (SecurityException e) {
            networkCallback = null;
        }
    }

    private boolean checkOnline() {
        if (connectivity == null) return true;
        Network n = connectivity.getActiveNetwork();
        if (n == null) return false;
        NetworkCapabilities caps = connectivity.getNetworkCapabilities(n);
        return caps != null
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
    }

    private void setOnline(boolean online) {
        if (isFinishing() || online == isOnline) return;
        isOnline = online;
        updateStatus();

        if (!online) {
            showOfflineBanner();
            return;
        }

        offlineBanner.setText("✓  Back online — checking for new seasonal releases…");
        offlineBanner.setTextColor(getColor(R.color.status_text));
        offlineBanner.setBackgroundColor(getColor(R.color.soft_green));
        SyncScheduler.syncNow(getApplicationContext());
        watchSync();
        uiHandler.postDelayed(() -> {
            if (isOnline && offlineBanner != null) {
                offlineBanner.animate().alpha(0f).setDuration(200)
                        .withEndAction(() -> offlineBanner.setVisibility(View.GONE));
            }
        }, 2500);
    }

    private void showOfflineBanner() {
        if (offlineBanner == null) return;
        offlineBanner.setText("⚡  Offline — browsing cached seasonal lists");
        offlineBanner.setTextColor(getColor(R.color.cat_exam));
        offlineBanner.setBackgroundColor(getColor(R.color.soft_orange));
        offlineBanner.animate().cancel();
        offlineBanner.setAlpha(0f);
        offlineBanner.setVisibility(View.VISIBLE);
        offlineBanner.animate().alpha(1f).setDuration(200);
    }

    private void maybeAskNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (IsekaiNotifications.hasPermission(this)) return;
        if (prefs.getBoolean(KEY_NOTIF_ASKED, false)) return;
        prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply();
        requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
    }

    private void showNotificationSettings() {
        LinearLayout box = ui.column();
        box.setPadding(ui.dp(20), ui.dp(20), ui.dp(20), ui.dp(8));

        box.addView(ui.text("Notifications", 18, ui.dark, true));
        TextView sub = ui.text("Get alerted when new seasonal isekai entries drop or premiere.",
                12, ui.muted, false);
        LinearLayout.LayoutParams sp = ui.params(-1, -2);
        sp.topMargin = ui.dp(4);
        sp.bottomMargin = ui.dp(16);
        box.addView(sub, sp);

        if (!IsekaiNotifications.hasPermission(this)) {
            TextView blocked = ui.text(
                    "⚠  Notifications are disabled. Tap here to allow them.",
                    12, getColor(R.color.cat_exam), true);
            blocked.setBackground(ui.roundDrawable(getColor(R.color.soft_orange), 12));
            blocked.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
            blocked.setOnClickListener(v -> requestNotificationsOrOpenSettings());
            LinearLayout.LayoutParams bp = ui.params(-1, -2);
            bp.bottomMargin = ui.dp(16);
            box.addView(blocked, bp);
        }

        box.addView(notificationSwitchRow(
                "New seasonal releases",
                "Alert when unseen isekai entries are published",
                IsekaiNotifications.KEY_RELEASES_ENABLED));
        box.addView(notificationSwitchRow(
                "Premiere & airing reminders",
                "The day before and morning of premieres on your Schedule tab",
                PremiereReminders.KEY_ENABLED));

        TextView test = ui.text("Send a test notification", 13, ui.blue, true);
        test.setGravity(Gravity.CENTER);
        test.setBackgroundResource(R.drawable.suggestion_pill);
        test.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12));
        test.setOnClickListener(v -> {
            if (!IsekaiNotifications.hasPermission(this)) {
                requestNotificationsOrOpenSettings();
                return;
            }
            IsekaiNotifications.sendTest(getApplicationContext());
            ui.toast("Test sent — check your notification shade");
        });
        LinearLayout.LayoutParams tp = ui.params(-1, -2);
        tp.topMargin = ui.dp(16);
        box.addView(test, tp);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setView(box)
                .setPositiveButton("Done", null)
                .create();
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(ui.roundDrawable(ui.cardBg, 20));
        }
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(ui.blue);
    }

    private View notificationSwitchRow(String title, String desc, String key) {
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, ui.dp(8), 0, ui.dp(8));

        LinearLayout texts = ui.column();
        texts.addView(ui.text(title, 14, ui.dark, true));
        TextView d = ui.text(desc, 11, ui.muted, false);
        LinearLayout.LayoutParams dp4 = ui.params(-1, -2);
        dp4.topMargin = ui.dp(4);
        texts.addView(d, dp4);
        row.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));

        Switch sw = new Switch(this);
        sw.setChecked(prefs.getBoolean(key, true));
        sw.setContentDescription(title);
        sw.setOnCheckedChangeListener((b, checked) -> {
            prefs.edit().putBoolean(key, checked).apply();
            if (checked && !IsekaiNotifications.hasPermission(this)) {
                requestNotificationsOrOpenSettings();
            }
        });
        row.addView(sw);
        return row;
    }

    private void requestNotificationsOrOpenSettings() {
        if (Build.VERSION.SDK_INT >= 33
                && (!prefs.getBoolean(KEY_NOTIF_ASKED, false)
                || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS))) {
            prefs.edit().putBoolean(KEY_NOTIF_ASKED, true).apply();
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
            return;
        }
        try {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        } catch (Exception e) {
            ui.toast("Open Settings → Apps → Isekai Darudere → Notifications");
        }
    }

    // =========================
    // SKELETONS & EMPTY STATE
    // =========================

    private void showSkeletons(LinearLayout list) {
        stopSkeletons();
        list.removeAllViews();
        for (int i = 0; i < 3; i++) {
            LinearLayout sk = ui.card();
            sk.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
            LinearLayout top = ui.row();
            top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(skeletonBlock(56, 80, 10));
            LinearLayout lines = ui.column();
            lines.setPadding(ui.dp(12), 0, 0, 0);
            lines.addView(skeletonBlock(160, 14, 6));
            View l2 = skeletonBlock(110, 10, 5);
            ((LinearLayout.LayoutParams) l2.getLayoutParams()).topMargin = ui.dp(8);
            lines.addView(l2);
            top.addView(lines);
            sk.addView(top);

            ObjectAnimator pulse = ObjectAnimator.ofFloat(sk, View.ALPHA, 1f, 0.45f);
            pulse.setDuration(700);
            pulse.setRepeatMode(ValueAnimator.REVERSE);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.start();
            skeletonAnimators.add(pulse);
            ui.addView(list, sk, 0, 12);
        }
    }

    private View skeletonBlock(int width, int height, int radius) {
        View v = new View(this);
        v.setBackground(ui.roundDrawable(ui.skeleton, radius));
        v.setLayoutParams(ui.params(width, height));
        return v;
    }

    private void stopSkeletons() {
        for (ValueAnimator a : skeletonAnimators) a.cancel();
        skeletonAnimators.clear();
    }

    private View emptyState(String title, String hint) {
        LinearLayout empty = ui.card();
        empty.setGravity(Gravity.CENTER_HORIZONTAL);
        empty.setPadding(ui.dp(24), ui.dp(32), ui.dp(24), ui.dp(32));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_empty);
        icon.setImageTintList(ColorStateList.valueOf(ui.blue));
        icon.setBackground(ui.roundDrawable(ui.pale, 32));
        icon.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(16));
        empty.addView(icon, ui.params(64, 64));

        TextView t = ui.text(title, 15, ui.dark, true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = ui.params(-2, -2);
        tp.topMargin = ui.dp(16);
        empty.addView(t, tp);

        TextView h = ui.text(hint, 12, ui.muted, false);
        h.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hp = ui.params(-2, -2);
        hp.topMargin = ui.dp(4);
        empty.addView(h, hp);
        return empty;
    }

    private void addText(String value, int size, int color, boolean bold, int top, int bottom) {
        TextView view = ui.text(value, size, color, bold);
        LinearLayout.LayoutParams p = ui.params(-1, -2);
        p.topMargin = ui.dp(top);
        p.bottomMargin = ui.dp(bottom);
        contentContainer.addView(view, p);
    }

    private String relativeTime(long millis) {
        return DateUtils.getRelativeTimeSpanString(
                millis, System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE
        ).toString();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (syncWork != null && syncObserver != null) syncWork.removeObserver(syncObserver);
        stopThinkingAnimation();
        stopCountdown();
        if (connectivity != null && networkCallback != null) {
            try { connectivity.unregisterNetworkCallback(networkCallback); } catch (Exception ignored) {}
        }
        stopSkeletons();
        uiHandler.removeCallbacksAndMessages(null);
        executor.shutdown();
        chatExecutor.shutdown();
    }
}
