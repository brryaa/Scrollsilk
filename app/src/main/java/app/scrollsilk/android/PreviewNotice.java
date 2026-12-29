package app.scrollsilk.android;

/** Keep the cause of stopping separate from whether any pixels were lost. */
enum PreviewNotice {
    NORMAL(R.string.preview, R.string.save),
    UNCERTAIN(R.string.uncertain, R.string.save_current),
    TRIMMED(R.string.trimmed, R.string.save_partial);

    final int title;
    final int saveLabel;

    PreviewNotice(int title, int saveLabel) {
        this.title = title;
        this.saveLabel = saveLabel;
    }

    static PreviewNotice forAppend(int newRows, int space) {
        if (space <= 0) return UNCERTAIN;
        if (newRows > space) return TRIMMED;
        return newRows == space ? UNCERTAIN : NORMAL;
    }

    PreviewNotice onFinish(boolean interrupted) {
        return this == NORMAL && interrupted ? UNCERTAIN : this;
    }

    static PreviewNotice fromName(String name) {
        if (TRIMMED.name().equals(name)) return TRIMMED;
        if (UNCERTAIN.name().equals(name)) return UNCERTAIN;
        return NORMAL;
    }
}
