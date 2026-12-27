public void onSubtitleMessage(Text subtitle) {
    if (subtitle == null) return;
    String raw = subtitle.getString();
    if (raw == null || raw.isBlank()) return;

    lastSubtitle = raw;
    lastSubtitleTime = System.currentTimeMillis();

    // ✅ FIX: kalau ada title yang menunggu subtitle, langsung tembak sekarang
    if (pendingTitle != null) {
        String title = pendingTitle;
        pendingTitle = null;
        fireTitleAlert(title, raw);
    }
}
