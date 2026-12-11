#!/usr/bin/env python3
"""
Parse the Excel judgments file and rebuild judgments.db with proper field extraction.
Fixes data quality issues from the bug report section 3.
"""
import openpyxl
import sqlite3
import re
import gzip
import shutil
import os
import sys

EXCEL_PATH = "google_drive/دانلود کامل آرای قضایی (1).xlsx"
DB_PATH = "judgments.db"
DB_GZ_PATH = "app/src/main/assets/judgments.db.gz"

# Persian digit mapping
FA_DIGITS = '۰۱۲۳۴۵۶۷۸۹'
AR_DIGITS = '٠١٢٣٤٥٦٧٨٩'

def normalize_persian_digits(text):
    if not text:
        return text
    result = []
    for ch in text:
        if ch in FA_DIGITS:
            result.append(str(FA_DIGITS.index(ch)))
        elif ch in AR_DIGITS:
            result.append(str(AR_DIGITS.index(ch)))
        else:
            result.append(ch)
    return ''.join(result)

def extract_field(text, patterns, default='—', stop_at=None):
    """Extract a field using regex patterns (first match wins).
    stop_at: list of keywords to truncate the value at."""
    if not text:
        return default
    for pattern in patterns:
        m = re.search(pattern, text, re.UNICODE)
        if m:
            val = m.group(m.lastindex or 0).strip()
            if val:
                # Truncate at stop keywords
                if stop_at:
                    for kw in stop_at:
                        pos = val.find(kw)
                        if pos >= 0:
                            val = val[:pos].strip()
                if val:
                    return val
    return default

def extract_date(text):
    """Extract Persian date in format YYYY/M/D or YYYY/MM/DD."""
    if not text:
        return None
    # Pattern: ۱۴۰۲/۰۲/۰۹ or ۱۴۰۲/۲/۹ or 1402/02/09
    patterns = [
        r'(\d{4})/(\d{1,2})/(\d{1,2})',
        r'(\d{4})[^\d/](\d{1,2})[^\d/](\d{1,2})',
    ]
    for pattern in patterns:
        m = re.search(pattern, text)
        if m:
            y, mth, d = m.group(1), m.group(2), m.group(3)
            # Validate year range (1300-1500 Persian)
            try:
                yi = int(y)
                if 1300 <= yi <= 1500:
                    return f"{y}/{int(mth):02d}/{int(d):02d}"
            except ValueError:
                pass
    return None

def extract_articles(text):
    """Extract article numbers from text like 'ماده ۴۷۷' or 'ماده 477'."""
    if not text:
        return []
    articles = set()
    # Pattern: ماده [number] or مواد [number]
    for m in re.finditer(r'ماد(?:ه|ه[\s‌]+)?[:\s]*(\d{1,5})', text, re.UNICODE):
        articles.add(m.group(1))
    # Pattern: المادة [number] (Arabic)
    for m in re.finditer(r'الماد[ةة]\s*(\d{1,5})', text, re.UNICODE):
        articles.add(m.group(1))
    return sorted(articles, key=int)

def extract_laws(text):
    """Extract law names like 'قانون ایین دادرسی کیفری' or 'قانون مدنی'."""
    if not text:
        return []
    laws = set()
    # Known Iranian law names (clean list)
    known_laws = [
        'قانون ایین دادرسی کیفری', 'قانون ایین دادرسی مدنی', 'قانون مدنی', 'قانون کیفری',
        'قانون impres', 'قانون Companies', 'قانون شركات', 'قانون بيمه', 'قانون بیمه',
        'قانون ماليات', 'قانون مالیات', 'قانون Car', 'قانون کار', 'قانون 교통',
        'قانون dec', 'قانون виконання', 'قانون angesehen',
    ]
    # Pattern: "ماده X قانون Y" - extract Y
    for m in re.finditer(r'ماد(?:ه|[\s‌]+)?\d{1,5}\s+([ا-یa-zA-Z\s]{3,50})', text, re.UNICODE):
        law = m.group(1).strip()
        # Clean up - remove trailing words
        law = re.sub(r'\s+(دادرسی|محکمه|دادگاه|شعبه|رییس|عضو|قاضی|وکیل|مدافع|مدعي|مدعى).+$', '', law, flags=re.UNICODE)
        law = law.strip()
        if len(law) > 3 and len(law) < 50:
            laws.add(law)
    
    # Pattern: standalone "قانون X" 
    for m in re.finditer(r'قانون\s+([ا-یa-zA-Z\s]{3,50})', text, re.UNICODE):
        law = m.group(1).strip()
        law = re.sub(r'\s+(دادرسی|محکمه|دادگاه|شعبه|رییس|عضو|قاضی|وکیل|مدافع|مدعي|مدعى).+$', '', law, flags=re.UNICODE)
        law = law.strip()
        if len(law) > 3 and len(law) < 50:
            laws.add(law)
    
    # Filter out junk
    junk_words = {'إي', 'إيـن', 'Consider', 'Consider', 'egen', '’apparence', '’apparences'}
    laws = {l for l in laws if l not in junk_words and not l.isdigit()}
    
    return sorted(laws)

def extract_title(text):
    """Extract a short title from the judgment text."""
    if not text:
        return "رای"
    # Try subject field first
    subj = extract_field(text, [
        r'موضوع\s*رسیدگی\s*:\s*([^\n\r]{5,80})',
        r'موضوع\s*:\s*([^\n\r]{5,80})',
        r'موضوع\s*تقاضا\s*:\s*([^\n\r]{5,80})',
    ], stop_at=['مرجع', 'هیات', 'رییس', 'عضو', 'دادخواه', 'متقاضی'])
    if subj != '—':
        return subj
    
    # Fallback: first meaningful line
    lines = text.split('\n')
    for line in lines:
        line = line.strip()
        if len(line) > 5 and len(line) < 100:
            # Skip common headers
            if any(kw in line for kw in ['پرونده', 'دادخواه', 'متقاضی', 'خوانده', 'فرامush', 'بسمه', 'رای دادگاه']):
                continue
            return line
    return "رای"

def extract_subject(text):
    """Extract subject field."""
    return extract_field(text, [
        r'موضوع\s*رسیدگی\s*:\s*([^\n\r]{3,100})',
        r'موضوع\s*:\s*([^\n\r]{3,100})',
        r'موضوع\s*تقاضا\s*:\s*([^\n\r]{3,100})',
    ], stop_at=['مرجع', 'هیات', 'رییس', 'عضو', 'دادخواه', 'متقاضی'], default='')

def extract_court(text):
    """Extract court/reference field."""
    return extract_field(text, [
        r'مرجع\s*رسیدگی\s*:\s*([^\n\r]{3,80})',
        r'شعبه\s*\d+',
    ], stop_at=['هیات', 'رییس', 'عضو', 'دادخواه', 'متقاضی'], default='')

def main():
    if not os.path.exists(EXCEL_PATH):
        print(f"ERROR: Excel file not found at {EXCEL_PATH}")
        sys.exit(1)

    print(f"Reading Excel: {EXCEL_PATH}")
    wb = openpyxl.load_workbook(EXCEL_PATH, read_only=True)
    ws = wb['Sheet1']

    rows = list(ws.iter_rows(min_row=2, values_only=True))
    print(f"Total rows: {len(rows)}")

    # Remove existing DB
    if os.path.exists(DB_PATH):
        os.remove(DB_PATH)

    conn = sqlite3.connect(DB_PATH)
    cur = conn.cursor()

    # Create tables
    cur.execute('''
        CREATE TABLE IF NOT EXISTS judgments (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            title TEXT,
            subject TEXT,
            court TEXT,
            date TEXT,
            text TEXT,
            articles TEXT,
            laws TEXT,
            article_nos TEXT
        )
    ''')
    cur.execute('''
        CREATE TABLE IF NOT EXISTS judgment_articles (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            judgment_id INTEGER,
            article_no TEXT,
            law TEXT,
            FOREIGN KEY (judgment_id) REFERENCES judgments(id)
        )
    ''')
    cur.execute('CREATE INDEX IF NOT EXISTS idx_judgments_date ON judgments(date)')
    cur.execute('CREATE INDEX IF NOT EXISTS idx_judgments_subject ON judgments(subject)')
    cur.execute('CREATE INDEX IF NOT EXISTS idx_judgments_articles ON judgments(article_nos)')
    cur.execute('CREATE INDEX IF NOT EXISTS idx_ja_article ON judgment_articles(article_no)')
    cur.execute('CREATE INDEX IF NOT EXISTS idx_ja_law ON judgment_articles(law)')

    stats = {
        'total': 0,
        'with_subject': 0,
        'with_date': 0,
        'with_court': 0,
        'with_laws': 0,
        'with_articles': 0,
        'duplicates': 0,
    }

    batch = []
    batch_size = 5000
    seen_texts = set()

    for idx, row in enumerate(rows):
        raw_text = row[0] if row and row[0] else ''
        if not raw_text or not raw_text.strip():
            continue

        stats['total'] += 1

        # Deduplicate by text hash
        text_hash = hash(raw_text.strip())
        if text_hash in seen_texts:
            stats['duplicates'] += 1
            continue
        seen_texts.add(text_hash)

        # Normalize digits
        text = normalize_persian_digits(raw_text)

        # Extract fields
        title = extract_title(text)
        subject = extract_subject(text)
        court = extract_court(text)
        date = extract_date(text)
        articles = extract_articles(text)
        laws = extract_laws(text)

        article_nos = ' '.join(articles) if articles else None
        laws_str = '، '.join(laws) if laws else None

        if subject:
            stats['with_subject'] += 1
        if date:
            stats['with_date'] += 1
        if court and court != '—':
            stats['with_court'] += 1
        if laws:
            stats['with_laws'] += 1
        if articles:
            stats['with_articles'] += 1

        batch.append((title, subject, court, date, text, laws_str, article_nos))

        if len(batch) >= batch_size:
            cur.executemany(
                'INSERT INTO judgments (title, subject, court, date, text, laws, article_nos) VALUES (?, ?, ?, ?, ?, ?, ?)',
                batch
            )
            batch = []
            if stats['total'] % 10000 == 0:
                print(f"  Processed {stats['total']} judgments...")

    # Insert remaining
    if batch:
        cur.executemany(
            'INSERT INTO judgments (title, subject, court, date, text, laws, article_nos) VALUES (?, ?, ?, ?, ?, ?, ?)',
            batch
        )

    # Build judgment_articles junction table from article_nos
    print("Building judgment_articles junction table...")
    cur.execute("SELECT id, article_nos FROM judgments WHERE article_nos IS NOT NULL AND article_nos != ''")
    ja_batch = []
    for jid, article_nos in cur.fetchall():
        for art in article_nos.split():
            art = art.strip()
            if art:
                ja_batch.append((jid, art, None))
        if len(ja_batch) >= 5000:
            cur.executemany(
                'INSERT INTO judgment_articles (judgment_id, article_no, law) VALUES (?, ?, ?)',
                ja_batch
            )
            ja_batch = []
    if ja_batch:
        cur.executemany(
            'INSERT INTO judgment_articles (judgment_id, article_no, law) VALUES (?, ?, ?)',
            ja_batch
        )

    conn.commit()

    # Print stats
    cur.execute("SELECT COUNT(*) FROM judgments")
    total = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgments WHERE subject != '' AND subject IS NOT NULL")
    with_subj = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgments WHERE date IS NOT NULL AND date != ''")
    with_date = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgments WHERE court IS NOT NULL AND court != '' AND court != '—'")
    with_court = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgments WHERE laws IS NOT NULL AND laws != ''")
    with_laws = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgments WHERE article_nos IS NOT NULL AND article_nos != ''")
    with_art = cur.fetchone()[0]
    cur.execute("SELECT COUNT(*) FROM judgment_articles")
    ja_count = cur.fetchone()[0]

    print(f'\n=== Statistics ===')
    print(f'Total judgments: {total}')
    print(f'Duplicates removed: {stats["duplicates"]}')
    print(f'With subject: {with_subj} ({with_subj/total*100:.1f}%)')
    print(f'With date: {with_date} ({with_date/total*100:.1f}%)')
    print(f'With court: {with_court} ({with_court/total*100:.1f}%)')
    print(f'With laws: {with_laws} ({with_laws/total*100:.1f}%)')
    print(f'With articles: {with_art} ({with_art/total*100:.1f}%)')
    print(f'Judgment-article rows: {ja_count}')

    conn.close()

    # Compress to .gz
    print(f'\nCompressing to {DB_GZ_PATH}...')
    os.makedirs(os.path.dirname(DB_GZ_PATH), exist_ok=True)
    with open(DB_PATH, 'rb') as f_in:
        with gzip.open(DB_GZ_PATH, 'wb', compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)

    db_size = os.path.getsize(DB_PATH)
    gz_size = os.path.getsize(DB_GZ_PATH)
    print(f'DB size: {db_size / 1024 / 1024:.1f} MB')
    print(f'GZ size: {gz_size / 1024 / 1024:.1f} MB')
    print('Done!')

if __name__ == '__main__':
    main()
PYEOF