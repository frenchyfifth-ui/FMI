# Repertoire Audit Tool

A clean, durable audit pipeline that uses official catalogs (PRO, MLC, Distributor) to flag gaps in your music repertoire data. **No scraping needed.**

## What It Does

This tool answers:

> **"Which of my songs are missing writers, publishers, splits, ISRCs, or mechanical matches?"**

It pulls from:
- Your PRO export (BMI / ASCAP)
- Mechanical data (The Mechanical Licensing Collective - MLC)
- Your distributor/label export (DistroKid, TuneCore, etc.)

## Quick Start

```bash
# Run the audit tool
python repertoire_audit.py
```

On first run, it will create sample CSV files in the `data/` directory for demonstration. Replace these with your actual exports.

## Data Sources

### 1. PRO Export (BMI/ASCAP/SESAC/etc.)

Export your works from your Performing Rights Organization portal. Expected CSV columns:

| Column | Description |
|--------|-------------|
| Work ID | Your PRO's work identifier |
| Title | Song title |
| ISWC | International Standard Musical Work Code |
| Writer Name | Writer's full name |
| Writer IPI | Writer's IPI number |
| Writer PRO | Writer's PRO affiliation |
| Writer Share | Writer's percentage share |
| Publisher Name | Publisher's name |
| Publisher IPI | Publisher's IPI number |
| Publisher PRO | Publisher's PRO affiliation |
| Publisher Share | Publisher's percentage share |
| ISRC | International Standard Recording Code |
| Artist | Recording artist name |
| Release Date | Release date |

### 2. MLC Export

Export from The Mechanical Licensing Collective. Expected CSV columns:

| Column | Description |
|--------|-------------|
| Work ID | MLC work identifier |
| Title | Song title |
| ISWC | ISWC code |
| Writers | Semicolon-separated list of writers |
| Publishers | Semicolon-separated list of publishers |

### 3. Distributor Export

Export from DistroKid, TuneCore, CD Baby, etc. Expected CSV columns:

| Column | Description |
|--------|-------------|
| Release ID | Distributor's release identifier |
| Title | Song title |
| Artist | Artist name |
| ISRC | ISRC code |
| Release Date | Release date |

### 4. MLC Unmatched (Optional)

Export of unmatched/pending royalties from MLC. Expected CSV columns:

| Column | Description |
|--------|-------------|
| Title | Song title |
| Artist | Artist name |
| ISRC | ISRC code |
| Amount | Unclaimed amount |

## What Gets Flagged

### Critical Issues
- **Writer shares ≠ 100%** - Total writer percentages don't add up
- **Publisher shares ≠ 100%** - Total publisher percentages don't add up
- **Missing publishers** - No publisher listed for a work
- **Missing writers** - No writer listed for a work

### High Priority
- **Missing ISRC/recordings** - Works without linked recordings
- **In PRO but not in MLC** - Works registered with PRO but missing from MLC
- **Distributor releases unlinked** - Releases with no matching work in PRO/MLC

### Medium Priority
- **Multiple writers without publisher** - Collaboration scenarios needing attention

### Action Required
- **Orphan money risk** - Unmatched MLC records with unclaimed royalties

## Output

The tool generates:
- `repertoire.db` - SQLite database with all imported data
- `audit_report.txt` - Human-readable audit report with flagged issues

## Weekly Routine

1. **Import** latest exports from PRO, MLC, and Distributor
2. **Run** the audit tool
3. **Fix** identified issues:
   - Correct split percentages
   - Add missing parties
   - Link ISRCs to works
4. **Re-run** until zero critical issues

## Customization

### Adjusting CSV Column Names

Edit the `load_*_csv()` functions to match your data source's exact column names:

```python
def load_pro_csv(conn, filepath):
    # Adjust these column names to match your PRO's export
    title = row.get('Title', '').strip()
    iswc = row.get('ISWC', '').strip()
    # ... etc
```

### Adding New Data Sources

Add new loader functions following the existing pattern:

```python
def load_custom_source_csv(conn, filepath):
    cur = conn.cursor()
    with open(filepath, newline='', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        for row in reader:
            # Process each row
            pass
    conn.commit()
```

## Database Schema

```sql
works           -- Core composition data
writers         -- Writer information per work
publishers      -- Publisher information per work
recordings      -- Recording/linkage data (ISRCs)
work_links      -- Cross-system matches (PRO ↔ MLC ↔ Distro)
mlc_unmatched   -- Unmatched MLC records (orphan money)
```

## Why This Approach?

- ✅ **Safe & Legal** - Uses official exports, no scraping
- ✅ **Durable** - Won't break when websites change
- ✅ **Repeatable** - Run weekly/monthly as part of your routine
- ✅ **Actionable** - Clear flags showing exactly what needs fixing
- ✅ **Extensible** - Easy to add new data sources or checks

## Upgrade Path

When you're ready for more power:

- Add a Streamlit UI for interactive viewing
- Store collaborator IPI/PRO info for auto-fill
- Track split agreements per song
- Monitor claimed vs unclaimed amounts from MLC reports
- Set up automated email alerts for critical issues

## License

MIT License - Use freely for your music business.

---

**Bottom line:** Don't chase the whole internet. Build a system that knows your catalog, checks official registries, and flags gaps before money gets stuck. That's how you turn songs into assets instead of loose files floating around.
