#!/usr/bin/env python3
"""
Repertoire Audit Tool

A clean, durable audit pipeline that uses official catalogs (PRO, MLC, Distributor)
to flag gaps in your music repertoire data. No scraping needed.

Usage:
    1. Export CSVs from your PRO, MLC, and Distributor
    2. Place them in the `data/` directory
    3. Run: python repertoire_audit.py
    4. Review the generated report
"""

import sqlite3
import csv
import re
from pathlib import Path
from datetime import datetime
from typing import Dict, List, Optional, Tuple, Any


# =============================================================================
# CONFIGURATION
# =============================================================================

DATA_DIR = Path("data")
DB_PATH = "repertoire.db"
REPORT_PATH = "audit_report.txt"


# =============================================================================
# DATA NORMALIZATION
# =============================================================================

def normalize_title(title: str) -> str:
    """Normalize a title for matching: lowercase, trim, remove punctuation."""
    if not title:
        return ""
    # Lowercase and trim
    t = title.lower().strip()
    # Remove common punctuation
    t = re.sub(r"[^\w\s]", "", t)
    # Collapse multiple spaces
    t = re.sub(r"\s+", " ", t)
    return t


def normalize_name(name: str) -> str:
    """Normalize a person/entity name for matching."""
    return normalize_title(name)


def parse_float(value: str, default: float = 0.0) -> float:
    """Safely parse a float from string."""
    if not value:
        return default
    try:
        return float(value.replace("%", "").strip())
    except (ValueError, AttributeError):
        return default


# =============================================================================
# DATABASE SCHEMA
# =============================================================================

def create_schema(conn: sqlite3.Connection) -> None:
    """Create the database schema for the audit tool."""
    cur = conn.cursor()
    
    # Works table (core composition data)
    cur.execute("""
        CREATE TABLE IF NOT EXISTS works (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            title TEXT NOT NULL,
            title_normalized TEXT NOT NULL,
            iswc TEXT,
            source TEXT NOT NULL,  -- 'pro', 'mlc', 'distro'
            source_work_id TEXT,
            created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        )
    """)
    
    # Writers table
    cur.execute("""
        CREATE TABLE IF NOT EXISTS writers (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            work_id INTEGER NOT NULL,
            name TEXT NOT NULL,
            name_normalized TEXT NOT NULL,
            ipi TEXT,
            pro TEXT,
            writer_share REAL DEFAULT 0.0,
            FOREIGN KEY (work_id) REFERENCES works(id)
        )
    """)
    
    # Publishers table
    cur.execute("""
        CREATE TABLE IF NOT EXISTS publishers (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            work_id INTEGER NOT NULL,
            name TEXT NOT NULL,
            name_normalized TEXT NOT NULL,
            ipi TEXT,
            pro TEXT,
            pub_share REAL DEFAULT 0.0,
            FOREIGN KEY (work_id) REFERENCES works(id)
        )
    """)
    
    # Recordings table (linked to works via ISRC)
    cur.execute("""
        CREATE TABLE IF NOT EXISTS recordings (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            work_id INTEGER,
            isrc TEXT NOT NULL,
            artist TEXT,
            artist_normalized TEXT,
            release_date TEXT,
            source TEXT NOT NULL,  -- 'distro', 'pro'
            source_release_id TEXT,
            FOREIGN KEY (work_id) REFERENCES works(id)
        )
    """)
    
    # Links table (to track cross-system matches)
    cur.execute("""
        CREATE TABLE IF NOT EXISTS work_links (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            pro_work_id INTEGER,
            mlc_work_id INTEGER,
            distro_work_id INTEGER,
            match_confidence TEXT,  -- 'high', 'medium', 'low'
            matched_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
            FOREIGN KEY (pro_work_id) REFERENCES works(id),
            FOREIGN KEY (mlc_work_id) REFERENCES works(id),
            FOREIGN KEY (distro_work_id) REFERENCES works(id)
        )
    """)
    
    # Unmatched MLC records (orphan money risk)
    cur.execute("""
        CREATE TABLE IF NOT EXISTS mlc_unmatched (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            title TEXT NOT NULL,
            title_normalized TEXT NOT NULL,
            artist TEXT,
            isrc TEXT,
            amount REAL,
            imported_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
        )
    """)
    
    conn.commit()


# =============================================================================
# CSV IMPORT FUNCTIONS
# =============================================================================

def load_pro_csv(conn: sqlite3.Connection, filepath: Path) -> int:
    """
    Load PRO (BMI/ASCAP) export CSV.
    
    Expected columns (adjust based on your PRO's export format):
    - Work ID, Title, ISWC, Writer Name, Writer IPI, Writer PRO, Writer Share
    - Publisher Name, Publisher IPI, Publisher PRO, Publisher Share
    - ISRC, Artist
    """
    cur = conn.cursor()
    count = 0
    
    with open(filepath, newline='', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        
        for row in reader:
            # Extract work-level data
            title = row.get('Title', '').strip()
            if not title:
                continue
                
            iswc = row.get('ISWC', '').strip() or None
            source_work_id = row.get('Work ID', '').strip()
            
            # Insert or get work
            title_norm = normalize_title(title)
            cur.execute("""
                INSERT INTO works (title, title_normalized, iswc, source, source_work_id)
                VALUES (?, ?, ?, 'pro', ?)
            """, (title, title_norm, iswc, source_work_id))
            work_id = cur.lastrowid
            
            # Writer data
            writer_name = row.get('Writer Name', '').strip()
            if writer_name:
                writer_ipi = row.get('Writer IPI', '').strip() or None
                writer_pro = row.get('Writer PRO', '').strip() or None
                writer_share = parse_float(row.get('Writer Share', '0'))
                
                cur.execute("""
                    INSERT INTO writers (work_id, name, name_normalized, ipi, pro, writer_share)
                    VALUES (?, ?, ?, ?, ?, ?)
                """, (work_id, writer_name, normalize_name(writer_name), 
                      writer_ipi, writer_pro, writer_share))
            
            # Publisher data
            pub_name = row.get('Publisher Name', '').strip()
            if pub_name:
                pub_ipi = row.get('Publisher IPI', '').strip() or None
                pub_pro = row.get('Publisher PRO', '').strip() or None
                pub_share = parse_float(row.get('Publisher Share', '0'))
                
                cur.execute("""
                    INSERT INTO publishers (work_id, name, name_normalized, ipi, pro, pub_share)
                    VALUES (?, ?, ?, ?, ?, ?)
                """, (work_id, pub_name, normalize_name(pub_name),
                      pub_ipi, pub_pro, pub_share))
            
            # Recording data (if ISRC present)
            isrc = row.get('ISRC', '').strip()
            if isrc:
                artist = row.get('Artist', '').strip()
                release_date = row.get('Release Date', '').strip() or None
                
                cur.execute("""
                    INSERT INTO recordings (work_id, isrc, artist, artist_normalized, release_date, source)
                    VALUES (?, ?, ?, ?, ?, 'pro')
                """, (work_id, isrc, artist, normalize_name(artist), release_date))
            
            count += 1
    
    conn.commit()
    return count


def load_mlc_csv(conn: sqlite3.Connection, filepath: Path) -> int:
    """
    Load MLC (Mechanical Licensing Collective) export CSV.
    
    Expected columns:
    - Work ID, Title, ISWC, Writer Names, Publisher Names, Shares
    """
    cur = conn.cursor()
    count = 0
    
    with open(filepath, newline='', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        
        for row in reader:
            title = row.get('Title', '').strip()
            if not title:
                continue
            
            iswc = row.get('ISWC', '').strip() or None
            source_work_id = row.get('Work ID', '').strip()
            
            title_norm = normalize_title(title)
            cur.execute("""
                INSERT INTO works (title, title_normalized, iswc, source, source_work_id)
                VALUES (?, ?, ?, 'mlc', ?)
            """, (title, title_norm, iswc, source_work_id))
            work_id = cur.lastrowid
            
            # Parse writers (format may vary; adjust parsing logic)
            writers_str = row.get('Writers', '')
            if writers_str:
                # Simple split by semicolon or comma
                writer_list = re.split(r'[;,]', writers_str)
                num_writers = len([w for w in writer_list if w.strip()])
                share_per_writer = 100.0 / num_writers if num_writers > 0 else 0
                
                for writer_name in writer_list:
                    writer_name = writer_name.strip()
                    if writer_name:
                        cur.execute("""
                            INSERT INTO writers (work_id, name, name_normalized, writer_share)
                            VALUES (?, ?, ?, ?)
                        """, (work_id, writer_name, normalize_name(writer_name), share_per_writer))
            
            # Parse publishers
            pubs_str = row.get('Publishers', '')
            if pubs_str:
                pub_list = re.split(r'[;,]', pubs_str)
                num_pubs = len([p for p in pub_list if p.strip()])
                share_per_pub = 100.0 / num_pubs if num_pubs > 0 else 0
                
                for pub_name in pub_list:
                    pub_name = pub_name.strip()
                    if pub_name:
                        cur.execute("""
                            INSERT INTO publishers (work_id, name, name_normalized, pub_share)
                            VALUES (?, ?, ?, ?)
                        """, (work_id, pub_name, normalize_name(pub_name), share_per_pub))
            
            count += 1
    
    conn.commit()
    return count


def load_distro_csv(conn: sqlite3.Connection, filepath: Path) -> int:
    """
    Load Distributor (DistroKid, TuneCore, etc.) export CSV.
    
    Expected columns:
    - Release ID, Title, Artist, ISRC, Release Date
    """
    cur = conn.cursor()
    count = 0
    
    with open(filepath, newline='', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        
        for row in reader:
            title = row.get('Title', '').strip()
            isrc = row.get('ISRC', '').strip()
            artist = row.get('Artist', '').strip()
            
            if not title or not isrc:
                continue
            
            release_id = row.get('Release ID', '').strip()
            release_date = row.get('Release Date', '').strip() or None
            
            title_norm = normalize_title(title)
            
            # Check if work already exists
            cur.execute("""
                SELECT id FROM works 
                WHERE title_normalized = ? AND source = 'distro'
            """, (title_norm,))
            existing = cur.fetchone()
            
            if existing:
                work_id = existing[0]
            else:
                cur.execute("""
                    INSERT INTO works (title, title_normalized, source, source_work_id)
                    VALUES (?, ?, 'distro', ?)
                """, (title, title_norm, release_id))
                work_id = cur.lastrowid
            
            # Add recording
            cur.execute("""
                INSERT INTO recordings (work_id, isrc, artist, artist_normalized, release_date, source, source_release_id)
                VALUES (?, ?, ?, ?, ?, 'distro', ?)
            """, (work_id, isrc, artist, normalize_name(artist), release_date, release_id))
            
            count += 1
    
    conn.commit()
    return count


def load_mlc_unmatched_csv(conn: sqlite3.Connection, filepath: Path) -> int:
    """Load MLC unmatched/pending records (orphan money risk)."""
    cur = conn.cursor()
    count = 0
    
    with open(filepath, newline='', encoding='utf-8') as f:
        reader = csv.DictReader(f)
        
        for row in reader:
            title = row.get('Title', '').strip()
            if not title:
                continue
            
            artist = row.get('Artist', '').strip() or None
            isrc = row.get('ISRC', '').strip() or None
            amount = parse_float(row.get('Amount', '0'))
            
            cur.execute("""
                INSERT INTO mlc_unmatched (title, title_normalized, artist, isrc, amount)
                VALUES (?, ?, ?, ?, ?)
            """, (title, normalize_title(title), artist, isrc, amount))
            count += 1
    
    conn.commit()
    return count


# =============================================================================
# MATCHING LOGIC
# =============================================================================

def match_works(conn: sqlite3.Connection) -> None:
    """Match works across PRO, MLC, and Distro sources."""
    cur = conn.cursor()
    
    # Match by ISRC (highest confidence)
    cur.execute("""
        INSERT OR IGNORE INTO work_links (pro_work_id, mlc_work_id, match_confidence)
        SELECT p.id, m.id, 'high'
        FROM works p
        JOIN works m ON p.source = 'pro' AND m.source = 'mlc'
        JOIN recordings r_p ON r_p.work_id = p.id
        JOIN recordings r_m ON r_m.work_id = m.id
        WHERE r_p.isrc = r_m.isrc
    """)
    
    # Match by ISWC (composition-level, high confidence)
    cur.execute("""
        INSERT OR IGNORE INTO work_links (pro_work_id, mlc_work_id, match_confidence)
        SELECT p.id, m.id, 'high'
        FROM works p
        JOIN works m ON p.source = 'pro' AND m.source = 'mlc'
        WHERE p.iswc IS NOT NULL AND m.iswc IS NOT NULL AND p.iswc = m.iswc
    """)
    
    # Match by normalized title + artist (medium confidence)
    cur.execute("""
        INSERT OR IGNORE INTO work_links (pro_work_id, mlc_work_id, match_confidence)
        SELECT p.id, m.id, 'medium'
        FROM works p
        JOIN works m ON p.source = 'pro' AND m.source = 'mlc'
        JOIN recordings r_p ON r_p.work_id = p.id
        JOIN recordings r_m ON r_m.work_id = m.id
        WHERE p.title_normalized = m.title_normalized
          AND r_p.artist_normalized = r_m.artist_normalized
    """)
    
    # Match by normalized title only (lower confidence)
    cur.execute("""
        INSERT OR IGNORE INTO work_links (pro_work_id, mlc_work_id, match_confidence)
        SELECT p.id, m.id, 'low'
        FROM works p
        JOIN works m ON p.source = 'pro' AND m.source = 'mlc'
        WHERE p.title_normalized = m.title_normalized
    """)
    
    conn.commit()


# =============================================================================
# AUDIT QUERIES
# =============================================================================

def run_audits(conn: sqlite3.Connection) -> Dict[str, List[Tuple]]:
    """Run all audit queries and return flagged issues."""
    cur = conn.cursor()
    results = {}
    
    # CRITICAL: Writer shares not summing to 100
    cur.execute("""
        SELECT w.title, SUM(wr.writer_share) as total
        FROM works w
        JOIN writers wr ON wr.work_id = w.id
        GROUP BY w.id
        HAVING ABS(total - 100.0) > 0.01
    """)
    results['critical_writer_shares'] = cur.fetchall()
    
    # CRITICAL: Publisher shares not summing to 100
    cur.execute("""
        SELECT w.title, SUM(p.pub_share) as total
        FROM works w
        JOIN publishers p ON p.work_id = w.id
        GROUP BY w.id
        HAVING ABS(total - 100.0) > 0.01
    """)
    results['critical_publisher_shares'] = cur.fetchall()
    
    # CRITICAL: Missing publishers
    cur.execute("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN publishers p ON p.work_id = w.id
        WHERE p.id IS NULL
    """)
    results['critical_missing_publishers'] = cur.fetchall()
    
    # CRITICAL: Missing writers
    cur.execute("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN writers wr ON wr.work_id = w.id
        WHERE wr.id IS NULL
    """)
    results['critical_missing_writers'] = cur.fetchall()
    
    # HIGH: Missing ISRC/recordings
    cur.execute("""
        SELECT DISTINCT w.title
        FROM works w
        LEFT JOIN recordings r ON r.work_id = w.id
        WHERE r.id IS NULL AND w.source IN ('pro', 'mlc')
    """)
    results['high_missing_isrc'] = cur.fetchall()
    
    # HIGH: In PRO but not in MLC
    cur.execute("""
        SELECT DISTINCT w.title
        FROM works w
        WHERE w.source = 'pro'
          AND NOT EXISTS (
              SELECT 1 FROM work_links wl WHERE wl.pro_work_id = w.id
          )
    """)
    results['high_pro_not_mlc'] = cur.fetchall()
    
    # HIGH: ISRC in distro but not linked to any work in PRO/MLC
    cur.execute("""
        SELECT DISTINCT r.isrc, r.artist
        FROM recordings r
        JOIN works w ON r.work_id = w.id
        WHERE r.source = 'distro'
          AND w.source = 'distro'
          AND NOT EXISTS (
              SELECT 1 FROM works w2 
              WHERE w2.source IN ('pro', 'mlc')
                AND w2.title_normalized = w.title_normalized
          )
    """)
    results['high_distro_unlinked'] = cur.fetchall()
    
    # MEDIUM: No publisher listed for specific collaborator scenarios
    # (This is a simplified check; real logic depends on your workflow)
    cur.execute("""
        SELECT w.title, COUNT(DISTINCT wr.id) as writer_count
        FROM works w
        JOIN writers wr ON wr.work_id = w.id
        LEFT JOIN publishers p ON p.work_id = w.id
        WHERE p.id IS NULL
        GROUP BY w.id
        HAVING writer_count > 1
    """)
    results['medium_multi_writer_no_pub'] = cur.fetchall()
    
    # ACTION: Orphan money risk (unmatched MLC)
    cur.execute("""
        SELECT title, artist, isrc, amount
        FROM mlc_unmatched
    """)
    results['action_orphan_money'] = cur.fetchall()
    
    return results


# =============================================================================
# REPORT GENERATION
# =============================================================================

def generate_report(results: Dict[str, List[Tuple]], output_path: Path) -> None:
    """Generate a human-readable audit report."""
    
    with open(output_path, 'w', encoding='utf-8') as f:
        f.write("=" * 70 + "\n")
        f.write("REPERTOIRE AUDIT REPORT\n")
        f.write(f"Generated: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')}\n")
        f.write("=" * 70 + "\n\n")
        
        # CRITICAL section
        f.write("[CRITICAL]\n")
        f.write("-" * 70 + "\n")
        
        if results['critical_writer_shares']:
            f.write("✗ Writer shares ≠ 100%:\n")
            for title, total in results['critical_writer_shares']:
                f.write(f"  • \"{title}\" → writer share = {total}% (should be 100%)\n")
            f.write("\n")
        
        if results['critical_publisher_shares']:
            f.write("✗ Publisher shares ≠ 100%:\n")
            for title, total in results['critical_publisher_shares']:
                f.write(f"  • \"{title}\" → publisher share = {total}% (should be 100%)\n")
            f.write("\n")
        
        if results['critical_missing_publishers']:
            f.write("✗ Missing publishers:\n")
            for (title,) in results['critical_missing_publishers']:
                f.write(f"  • \"{title}\" → no publisher listed\n")
            f.write("\n")
        
        if results['critical_missing_writers']:
            f.write("✗ Missing writers:\n")
            for (title,) in results['critical_missing_writers']:
                f.write(f"  • \"{title}\" → no writer listed\n")
            f.write("\n")
        
        if not any([results['critical_writer_shares'], results['critical_publisher_shares'],
                   results['critical_missing_publishers'], results['critical_missing_writers']]):
            f.write("✓ No critical issues found!\n\n")
        
        # HIGH section
        f.write("[HIGH]\n")
        f.write("-" * 70 + "\n")
        
        if results['high_missing_isrc']:
            f.write("⚠ Missing ISRC / recordings:\n")
            for (title,) in results['high_missing_isrc']:
                f.write(f"  • \"{title}\" → no ISRC linked\n")
            f.write("\n")
        
        if results['high_pro_not_mlc']:
            f.write("⚠ In PRO but missing in MLC:\n")
            for (title,) in results['high_pro_not_mlc']:
                f.write(f"  • \"{title}\" → registered in PRO, not found in MLC\n")
            f.write("\n")
        
        if results['high_distro_unlinked']:
            f.write("⚠ Distributor releases not linked to works:\n")
            for isrc, artist in results['high_distro_unlinked']:
                f.write(f"  • ISRC: {isrc} (Artist: {artist}) → no matching work in PRO/MLC\n")
            f.write("\n")
        
        if not any([results['high_missing_isrc'], results['high_pro_not_mlc'], 
                   results['high_distro_unlinked']]):
            f.write("✓ No high-priority issues found!\n\n")
        
        # MEDIUM section
        f.write("[MEDIUM]\n")
        f.write("-" * 70 + "\n")
        
        if results['medium_multi_writer_no_pub']:
            f.write("• Multiple writers without publisher:\n")
            for title, count in results['medium_multi_writer_no_pub']:
                f.write(f"  • \"{title}\" → {count} writer(s), no publisher listed\n")
            f.write("\n")
        else:
            f.write("✓ No medium-priority issues found!\n\n")
        
        # ACTION section
        f.write("[ACTION REQUIRED]\n")
        f.write("-" * 70 + "\n")
        
        if results['action_orphan_money']:
            f.write("💰 Potential orphan money (unmatched MLC records):\n")
            for title, artist, isrc, amount in results['action_orphan_money']:
                isrc_str = f" (ISRC: {isrc})" if isrc else ""
                artist_str = f" by {artist}" if artist else ""
                f.write(f"  • \"{title}\"{artist_str}{isrc_str} → ${amount:.2f} unclaimed\n")
            f.write("\n")
        else:
            f.write("✓ No orphan money risks identified!\n\n")
        
        # Summary
        f.write("=" * 70 + "\n")
        f.write("SUMMARY\n")
        f.write("=" * 70 + "\n")
        
        critical_count = (
            len(results['critical_writer_shares']) +
            len(results['critical_publisher_shares']) +
            len(results['critical_missing_publishers']) +
            len(results['critical_missing_writers'])
        )
        high_count = (
            len(results['high_missing_isrc']) +
            len(results['high_pro_not_mlc']) +
            len(results['high_distro_unlinked'])
        )
        medium_count = len(results['medium_multi_writer_no_pub'])
        action_count = len(results['action_orphan_money'])
        
        f.write(f"Critical: {critical_count} | High: {high_count} | Medium: {medium_count} | Action: {action_count}\n\n")
        
        if critical_count == 0 and high_count == 0:
            f.write("🎉 Your repertoire looks clean! Keep up the good work.\n")
        else:
            f.write("📋 Recommended actions:\n")
            if results['critical_writer_shares'] or results['critical_publisher_shares']:
                f.write("  1. Fix incorrect share percentages to total 100%\n")
            if results['critical_missing_publishers'] or results['critical_missing_writers']:
                f.write("  2. Add missing publishers and writers\n")
            if results['high_missing_isrc']:
                f.write("  3. Link ISRCs to compositions\n")
            if results['high_pro_not_mlc']:
                f.write("  4. Register missing works in MLC\n")
            if results['action_orphan_money']:
                f.write("  5. Claim orphan money from MLC unmatched records\n")
        
        f.write("\n" + "=" * 70 + "\n")
        f.write("End of Report\n")


# =============================================================================
# MAIN EXECUTION
# =============================================================================

def main():
    """Main entry point for the audit tool."""
    print("🎵 Repertoire Audit Tool")
    print("=" * 50)
    
    # Ensure data directory exists
    DATA_DIR.mkdir(exist_ok=True)
    
    # Create sample data files if none exist
    sample_files_created = False
    if not list(DATA_DIR.glob("*.csv")):
        print("\n📁 No CSV files found in data/. Creating sample files...")
        create_sample_data()
        sample_files_created = True
    
    # Connect to database
    conn = sqlite3.connect(DB_PATH)
    
    try:
        # Create schema
        print("\n🔧 Setting up database schema...")
        create_schema(conn)
        
        # Load data from CSVs
        print("\n📥 Importing data...")
        
        pro_file = DATA_DIR / "pro_export.csv"
        if pro_file.exists():
            count = load_pro_csv(conn, pro_file)
            print(f"   ✓ Loaded {count} records from PRO export")
        else:
            print(f"   ⚠ Skipping PRO export ({pro_file} not found)")
        
        mlc_file = DATA_DIR / "mlc_export.csv"
        if mlc_file.exists():
            count = load_mlc_csv(conn, mlc_file)
            print(f"   ✓ Loaded {count} records from MLC export")
        else:
            print(f"   ⚠ Skipping MLC export ({mlc_file} not found)")
        
        distro_file = DATA_DIR / "distro_export.csv"
        if distro_file.exists():
            count = load_distro_csv(conn, distro_file)
            print(f"   ✓ Loaded {count} records from Distributor export")
        else:
            print(f"   ⚠ Skipping Distributor export ({distro_file} not found)")
        
        unmatched_file = DATA_DIR / "mlc_unmatched.csv"
        if unmatched_file.exists():
            count = load_mlc_unmatched_csv(conn, unmatched_file)
            print(f"   ✓ Loaded {count} unmatched MLC records")
        else:
            print(f"   ⚠ Skipping MLC unmatched ({unmatched_file} not found)")
        
        # Match works across systems
        print("\n🔗 Matching works across systems...")
        match_works(conn)
        print("   ✓ Matching complete")
        
        # Run audits
        print("\n🔍 Running audit checks...")
        results = run_audits(conn)
        
        # Generate report
        print(f"\n📄 Generating report: {REPORT_PATH}")
        generate_report(results, Path(REPORT_PATH))
        
        print("\n" + "=" * 50)
        print("✅ Audit complete! Review the report for details.")
        print(f"   Report saved to: {REPORT_PATH}")
        
        # Print summary to console
        critical_count = (
            len(results['critical_writer_shares']) +
            len(results['critical_publisher_shares']) +
            len(results['critical_missing_publishers']) +
            len(results['critical_missing_writers'])
        )
        high_count = (
            len(results['high_missing_isrc']) +
            len(results['high_pro_not_mlc']) +
            len(results['high_distro_unlinked'])
        )
        
        if critical_count == 0 and high_count == 0:
            print("\n🎉 All clear! No critical or high-priority issues found.")
        else:
            print(f"\n⚠ Found {critical_count} critical and {high_count} high-priority issues.")
            print("   See the full report for details.")
    
    finally:
        conn.close()


def create_sample_data():
    """Create sample CSV files for testing/demo purposes."""
    
    # Sample PRO export
    pro_data = [
        {
            'Work ID': 'W001', 'Title': 'Demon Seed', 'ISWC': 'T-123456789-0',
            'Writer Name': 'John Doe', 'Writer IPI': '00123456789', 'Writer PRO': 'ASCAP', 'Writer Share': '50',
            'Publisher Name': 'Doe Publishing', 'Publisher IPI': '00987654321', 'Publisher PRO': 'ASCAP', 'Publisher Share': '75',
            'ISRC': 'USXXX2400001', 'Artist': 'John Doe', 'Release Date': '2024-01-15'
        },
        {
            'Work ID': 'W002', 'Title': 'Track X', 'ISWC': '',
            'Writer Name': 'Jane Smith', 'Writer IPI': '', 'Writer PRO': 'BMI', 'Writer Share': '100',
            'Publisher Name': '', 'Publisher IPI': '', 'Publisher PRO': '', 'Publisher Share': '0',
            'ISRC': '', 'Artist': '', 'Release Date': ''
        },
        {
            'Work ID': 'W003', 'Title': 'Song Y', 'ISWC': 'T-987654321-0',
            'Writer Name': 'Bob Wilson', 'Writer IPI': '00111222333', 'Writer PRO': 'ASCAP', 'Writer Share': '100',
            'Publisher Name': 'Wilson Music', 'Publisher IPI': '00444555666', 'Publisher PRO': 'ASCAP', 'Publisher Share': '100',
            'ISRC': 'USXXX2400003', 'Artist': 'Bob Wilson', 'Release Date': '2024-02-20'
        },
    ]
    
    with open(DATA_DIR / "pro_export.csv", 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=pro_data[0].keys())
        writer.writeheader()
        writer.writerows(pro_data)
    
    # Sample MLC export
    mlc_data = [
        {
            'Work ID': 'MLC001', 'Title': 'Demon Seed', 'ISWC': 'T-123456789-0',
            'Writers': 'John Doe', 'Publishers': 'Doe Publishing'
        },
        {
            'Work ID': 'MLC002', 'Title': 'Song Z', 'ISWC': '',
            'Writers': 'Alice Brown; Charlie Green', 'Publishers': ''
        },
    ]
    
    with open(DATA_DIR / "mlc_export.csv", 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=mlc_data[0].keys())
        writer.writeheader()
        writer.writerows(mlc_data)
    
    # Sample Distributor export
    distro_data = [
        {
            'Release ID': 'R001', 'Title': 'Demon Seed', 'Artist': 'John Doe',
            'ISRC': 'USXXX2400001', 'Release Date': '2024-01-15'
        },
        {
            'Release ID': 'R002', 'Title': 'New Track', 'Artist': 'Unknown Artist',
            'ISRC': 'USXXX2400099', 'Release Date': '2024-03-01'
        },
    ]
    
    with open(DATA_DIR / "distro_export.csv", 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=distro_data[0].keys())
        writer.writeheader()
        writer.writerows(distro_data)
    
    # Sample MLC unmatched
    unmatched_data = [
        {
            'Title': 'Mystery Song', 'Artist': 'Some Artist',
            'ISRC': 'USXXX2400088', 'Amount': '125.50'
        },
    ]
    
    with open(DATA_DIR / "mlc_unmatched.csv", 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=unmatched_data[0].keys())
        writer.writeheader()
        writer.writerows(unmatched_data)
    
    print("   ✓ Created sample CSV files in data/")


if __name__ == "__main__":
    main()
