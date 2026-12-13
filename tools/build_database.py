#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
ساخت پایگاه داده پیش‌آماده برنامه «آرای قضایی» از فایل judgments_data.json.gz
--------------------------------------------------------------------------
ورودی : data/judgments_data.json.gz  (لیست [{"id":..,"content":".."}, ...])
خروجی : assets/judgments.db.gz          (SQLite فشرده، آمادهٔ کپی در اولین اجرا)

اجرا:
    python3 tools/build_database.py
"""
import gzip
import json
import os
import re
import sqlite3
import sys
import unicodedata

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, 'app', 'src', 'main', 'assets')
SRC = os.path.join(ROOT, 'data', 'judgments_data.json.gz')
SRC_FALLBACK = os.path.join(ASSETS, 'judgments_data.json.gz')
OUT_DB = os.path.join(ASSETS, 'judgments.db')
OUT_GZ = os.path.join(ASSETS, 'judgments.db.gz')

FA_DIGITS = str.maketrans('۰۱۲۳۴۵۶۷۸۹٠١٢٣٤٥٦٧٨٩', '01234567890123456789')


def norm(text):
    """یکسان‌سازی حروف عربی/فارسی برای جستجوی دقیق‌تر و ذخیره‌سازی سبک‌تر."""
    if not text:
        return ''
    text = unicodedata.normalize('NFC', text)
    text = text.replace('ي', 'ی').replace('ك', 'ک').replace('ۀ', 'ه').replace('ة', 'ه')
    text = text.replace('أ', 'ا').replace('إ', 'ا')
    text = re.sub('ا{2,}', 'ا', text)
    text = text.replace('\u200f', ' ').replace('\u200e', ' ')
    text = re.sub(r'[ \t\u00a0]+', ' ', text)
    return text.strip()


STEMS = [
    'تجدیدنظرخواهان', 'تجدیدنظرخواه', 'تجدیدنظرخوانده', 'تجدیدنظرخواندگان',
    'مشتکی‌عنه', 'مشتکی عنه', 'شاکیان', 'شکات', 'شاکی', 'متهمین', 'متهمان', 'متهم',
    'خواندگان', 'خوانده', 'خواهانها', 'خواهان', 'خواسته‌ها', 'خواسته ها', 'خواسته',
    'اتهام‌ها', 'اتهام ها', 'اتهامات', 'اتهام', 'موضوع رسیدگی', 'موضوع', 'مرجع رسیدگی',
    'مرجع', 'دادگاه', 'شعبه', 'رییس شعبه', 'رییس', 'ریاست', 'عضو معاون', 'مستشاران',
    'مستشار', 'قاضی', 'قضات', 'رأی دادگاه', 'رای دادگاه', 'رأی صادره', 'رای صادره',
    'رأی', 'رای', 'حکم', 'مقرر', 'گردش کار', 'گردشکار', 'خلاصه جریان پرونده',
    'خلاصه ی جریان پرونده', 'دلایل', 'استدلال', 'تاریخ', 'شماره دادنامه',
    'شماره دادخواست', 'شماره پرونده', 'پرونده کلاسه', 'کلاسه', 'دادنامه', 'دادخواست',
    'با وکالت', 'به نشانی', 'ختم رسیدگی', 'شماره', 'بسمه تعالی', 'نتیجه', 'جهت‌ها',
]
STEMS = sorted(set(STEMS), key=len, reverse=True)
LABEL_RE = re.compile(
    r'(?<![\u0600-\u06FF])(' + '|'.join(re.escape(s) for s in STEMS) +
    r')(?:ها|های|ان|ین|گان|گانه|ات)?\s*[:：]')


def segments(text):
    out = []
    ms = list(LABEL_RE.finditer(text))
    for i, m in enumerate(ms):
        end = ms[i + 1].start() if i + 1 < len(ms) else min(len(text), m.end() + 400)
        val = re.sub(r'\s+', ' ', text[m.end():end]).strip(' *،,.-؛;')
        if len(val) >= 2:
            out.append((m.group(1), val))
    return out


ART_RE = re.compile(r'(?:ماده|مواد)\s*[یي]?\s*([0-9۰-۹]{1,4})(?![0-9۰-۹])')
LAW_RE = re.compile(r'قانون\s+(?:مجازات\s+(?:اسلامی|اشخاص\s+حقوقی)|آیین\s+دادرسی\s+(?:کیفری|مدنی)|'
                    r'مدنی|تجارت|کار|حمایت\s+خانواده|ثبت\s+اسناد\s+و\s+املاک|مبارزه\s+با\s+مواد\s+مخدر|'
                    r'جرایم\s+رایانه\s*ای|صدور\s+چک|دیوان\s+عدالت\s+اداری|بیمه|شهرداری|'
                    r'تشکیل\s+دادگاه)|قانون\s+مجازات\s+اسلامی')

CATEGORY_RULES = [
    ('امور کیفری', ['کیفری', 'جزایی', 'جعل', 'کلاهبرداری', 'کلاه بردار', 'سرقت', 'قتل', 'ضرب و جرح',
                    'مواد مخدر', 'حبس', 'تعزیر', 'حدود', 'قصاص', 'دیه', 'ارتشا', 'رشوه', 'اختلاس',
                    'افترا', 'تهدید', 'توهین', 'متهم', 'اتهام', 'شاکی', 'شکات', 'مشتکی عنه',
                    'کیفرخواست', 'قرار بازداشت', 'خیانت در امانت', 'چک بلامحل', 'مباشرت در جعل',
                    'معاونت در', 'طعن', 'آدم‌ربایی', 'جرایم رایانه']),
    ('امور خانواده', ['خانواده', 'طلاق', 'مهریه', 'نفقه', 'حضانت', 'تمکین', 'نکاح', 'زوج', 'زوجه',
                      'زوجین', 'ارث', 'عدّه', 'رجعیت', 'اجرت المثل ایام زوجیت', 'صداق']),
    ('امور ثبتی', ['ثبتی', 'ثبت اسناد', 'سند مالکیت', 'دفترخانه', 'سند رسمی', 'پلاک ثبتی',
                   'هیات نظارت', 'ثبت ملک', 'سند تک برگ', 'خلع ید', 'مزاحمت از حق', 'سند شش دانگ']),
    ('امور اداری', ['اداری', 'دیوان عدالت', 'شهرداری', 'استخدام', 'کارمند', 'تخلفات اداری',
                    'بازنشستگی', 'پاداش', 'مستخدم', 'کمیسیون', 'ماده ۱۰۰ شهرداری', 'استخدامی']),
    ('امور کار', ['کارگر', 'کارفرما', 'حقوق و مزایا', 'بیمه بیکاری', 'تأمین اجتماعی', 'تامین اجتماعی',
                  'هیات تشخیص', 'بیمه شده', 'مزایای پایان کار', 'سنوات', 'عیدی', 'قانون کار',
                  'بیمه‌شده', 'کارگاه']),
    ('امور مدنی', ['خواهان', 'خوانده', 'خواسته', 'الزام', 'مطالبه', 'ابطال', 'فسخ', 'اجاره', 'صلح',
                   'بیع', 'چک', 'سفته', 'وجه التزام', 'خسارت', 'مبایعه نامه', 'داور', 'داوری',
                   'سند عادی', 'اجراییه', 'توقیف اموال', 'اعسار', 'مطالبه وجه', 'دین', 'مبیع',
                   'ثمن', 'وصول چک', 'قرارداد']),
]


def classify(text):
    head = text[:2500]
    scores = {}
    for cat, kws in CATEGORY_RULES:
        scores[cat] = sum(head.count(k) for k in kws)
    best = max(scores, key=scores.get)
    return best if scores[best] > 0 else 'متفرقه'


def extract_articles(text):
    arts = []
    for m in ART_RE.finditer(text):
        n = m.group(1).translate(FA_DIGITS).lstrip('0')
        if n and n not in arts:
            arts.append(n)
        if len(arts) >= 20:
            break
    return arts


def extract_laws(text):
    found = []
    for m in LAW_RE.finditer(text):
        law = re.sub(r'\s+', ' ', m.group(0)).strip()
        if law not in found:
            found.append(law)
        if len(found) >= 5:
            break
    return found


def summarize(text, n=200):
    t = re.sub(r'\s+', ' ', text).strip()
    if len(t) <= n:
        return t
    cut = t[:n]
    sp = cut.rfind(' ')
    if sp > n * 0.55:
        cut = cut[:sp]
    return cut.strip(' ،.') + '…'


HONOR = ('آقای', 'اقای', 'خانم', 'شرکت', 'سازمان', 'اداره', 'آقایان', 'خانمها', 'وزارت', 'بانک',
         'شهرداری', 'دانشگاه', 'بیمه', 'موسسه', 'مؤسسه', 'تعاونی', 'کارخانه')
NAME_STOP = ('نسبت', 'به', 'در', 'با', 'از', 'که', 'و', 'علیه', 'طرفیت', 'خواسته', 'موضوع', 'مبنی',
             'دایر', 'مبادرت', 'رأی', 'رای', 'حکم', 'قرار', 'دادنامه', 'دادگاه', 'شعبه', 'تاریخ',
             'مورخ', 'وارد', 'نظر', 'جهت', 'خود', 'ایشان', 'نامبرده', 'مشارالیه', 'وی', 'این')


def extract_parties(text, segs):
    """استخراج طرفین: برچسب‌های صریح، سپس الگوی «به طرفیت ...»."""
    labels = {'خواهان', 'خوانده', 'شاکی', 'شاکیان', 'شکات', 'متهم', 'متهمین', 'متهمان',
              'مشتکی‌عنه', 'مشتکی عنه', 'تجدیدنظرخواه', 'تجدیدنظرخواهان',
              'تجدیدنظرخوانده', 'تجدیدنظرخواندگان'}
    out = []
    for lab, val in segs:
        if lab in labels:
            v = val.split(' به نشانی')[0]
            v = re.split(r'\s(?:خواسته|موضوع|اتهام|مرجع|تاریخ|دادگاه|بسمه)\s*[:：]?', v)[0]
            v = v.strip(' *،')[:140]
            if len(v) >= 3:
                out.append(f'{lab}：{v}')
        if len(out) >= 4:
            break
    if not out:
        for pat in (r'(?:به\s+)?طرفیت\s+([^\n]{3,160}?)(?=\s(?:به\s+خواسته|به\s+موضوع|'
                    r'مبنی|دایر|که|نسبت\s+به|به\s+علت|بابت|در\s+خصوص))',
                    r'تجدیدنظرخواهی\s+([^\n]{3,90}?)\s+(?:از|نسبت\s+به)\s',
                    r'دعوای\s+([^\n]{3,90}?)\s+(?:به\s+طرفیت|علیه|نسبت\s+به)'):
            m = re.search(pat, text)
            if m:
                v = re.sub(r'\s+', ' ', m.group(1)).strip(' *،.؛').strip()
                if len(v) >= 4:
                    out.append('طرفین：' + v)
                    break
    return ' | '.join(out)[:420]


def extract_case_number(s):
    for lab in ('شماره دادنامه', 'شماره پرونده', 'کلاسه'):
        m = re.search(lab + r'\s*[:：]?\s*([0-9۰-۹][0-9۰-۹/\-]{3,})', s)
        if m:
            return m.group(1).translate(FA_DIGITS).strip('-/ ')
    m = re.search(r'(?:دادنامه|دادخواست|پرونده)\s*(?:کلاسه\s*)?شماره\s*[:؛]?\s*'
                  r'([0-9۰-۹][0-9۰-۹/\-]{3,})', s)
    if m:
        return m.group(1).translate(FA_DIGITS).strip('-/ ')
    m = re.search(r'کلاسه\s*[:؛]?\s*([0-9۰-۹][0-9۰-۹/\-]{3,})', s)
    return m.group(1).translate(FA_DIGITS).strip('-/ ') if m else ''


COURT_RE = re.compile(
    r'((?:دیوان\s+عالی\s+کشور|دیوان\s+عدالت\s+اداری)|'
    r'(?:شعبه\s+[0-9۰-۹]{1,3}\s+)?دادگاه\s+(?:تجدیدنظر|عمومی|کیفری|حقوقی|انقلاب|اداری|کار|'
    r'خانواده|صلح|نظامی|ویژه|بدوی)[^\n،:؛.]{0,40})')

JUDGE_RE = re.compile(r'(?:رییس|رئیس|ریاست)\s+(?:محترم\s+)?(شعبه\s*[0-9۰-۹]{1,3}'
                      r'(?:\s+دادگاه\s+[^\n،:؛.0-9]{2,25})?|دیوان\s+(?:عالی\s+کشور|'
                      r'عدالت\s+اداری)|دادگاه\s+(?:تجدیدنظر|عمومی|کیفری|حقوقی|بدوی|'
                      r'انقلاب|اداری|کار|خانواده|صلح)[^\n،:؛.0-9]{0,25})')


def improve(row):
    s = row['search']
    segs = segments(s)
    if not row['caseNumber']:
        row['caseNumber'] = extract_case_number(s)
    if not row['parties']:
        row['parties'] = extract_parties(s, segs)
    if not row['court']:
        m = COURT_RE.search(s)
        if m:
            c = m.group(1).strip()
            c = re.split(r'\s(?:که|و|با|در|به)\s', c)[0]
            c = re.split(r'\s*[ـ\-]\s*', c)[0]
            row['court'] = c.strip()[:80]
    if not row['judges']:
        js = []
        for m in JUDGE_RE.finditer(s):
            v = m.group(1).strip(' *،-')
            v = re.sub(r'\s+', ' ', v)
            if 3 <= len(v) <= 30 and v not in js:
                js.append(v)
            if len(js) >= 3:
                break
        if not js:
            m = re.search(r'(?:رییس|رئیس)\s+شعبه\s*[0-9۰-۹]{1,3}[^\n]{0,70}?'
                          r'\s*[ـ\-]\s*([^\n]{3,90})', s)
            if m:
                v = re.sub(r'\s+', ' ', m.group(1)).strip(' *،-')
                if len(v) >= 3:
                    js.append(v)
        row['judges'] = ' | '.join(js)
    return row


def build_row(content):
    s = norm(content)
    segs = segments(s)

    subject = ''
    for lab in ('خواسته‌ها', 'خواسته ها', 'خواسته', 'موضوع رسیدگی', 'اتهام‌ها', 'اتهام ها',
                'اتهامات', 'اتهام', 'موضوع'):
        for l2, v in segs:
            if l2 == lab:
                subject = re.split(r'\s(?:مرجع رسیدگی|گردش ?کار|تاریخ|دادگاه|بسمه)\s*[:：]?', v)[0]
                break
        if subject:
            break
    if not subject:
        m = re.search(r'(?:در\s+خصوص\s+(?:دعوای|دعوی|شکایت|اتهام|تجدیدنظرخواهی)\s*|'
                      r'موضوع\s+(?:دعوا|دعوی|پرونده)\s*[:：]?\s*|با\s+موضوع\s+)([^\n]{4,140})',
                      s)
        subject = re.sub(r'\s+', ' ', m.group(1)) if m else ''
    if not subject:
        m = re.search(r'^(?:در\s+خصوص\s+)?(?:تجدیدنظرخواهی|دعوای|شکایت|درخواست|اعتراض)\s+'
                      r'([^\n]{6,120})', s)
        if m:
            subject = re.sub(r'\s+', ' ', m.group(1))
    if not subject:
        subject = summarize(s, 110)
    subject = subject.strip(' *،.:؛')[:180]

    arts = extract_articles(s)
    laws = extract_laws(s)
    cat = classify(s)
    row = dict(
        caseNumber='', parties='', subject=subject, court='', judges='',
        articles=arts, laws=laws, category=cat,
        summary=summarize(s), fullContent=s, search=s, length=len(s),
    )
    row = improve(row)
    for k in ('caseNumber', 'parties', 'subject', 'court', 'judges'):
        row[k] = row[k] or '—'
    return row


SCHEMA = """
CREATE TABLE judgments (
    id INTEGER PRIMARY KEY,
    case_number TEXT NOT NULL,
    parties TEXT NOT NULL,
    subject TEXT NOT NULL,
    court TEXT NOT NULL,
    judges TEXT NOT NULL,
    articles TEXT NOT NULL,
    laws TEXT NOT NULL,
    category TEXT NOT NULL,
    summary TEXT NOT NULL,
    full_content TEXT NOT NULL,
    length INTEGER NOT NULL,
    is_favorite INTEGER NOT NULL DEFAULT 0,
    head TEXT NOT NULL
);
CREATE INDEX idx_cat ON judgments(category);
CREATE INDEX idx_fav ON judgments(is_favorite);
CREATE TABLE heads (id INTEGER PRIMARY KEY, head TEXT NOT NULL);
CREATE TABLE articles (article INTEGER PRIMARY KEY, cnt INTEGER NOT NULL);
CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL);
"""


def main():
    src = SRC if os.path.exists(SRC) else SRC_FALLBACK
    if not os.path.exists(src):
        sys.exit(f'فایل منبع پیدا نشد: {SRC}')
    with gzip.open(src, 'rt', encoding='utf-8') as f:
        data = json.load(f)
    print(f'خوانده شد: {len(data):,} رای')

    if os.path.exists(OUT_DB):
        os.remove(OUT_DB)
    con = sqlite3.connect(OUT_DB)
    con.executescript(SCHEMA)

    art_counter = {}
    rows = []
    for i, item in enumerate(data, start=1):
        try:
            r = build_row(item.get('content', ''))
        except Exception as e:  # noqa: BLE001
            print('خطا در رکورد', item.get('id'), e)
            continue
        head = ' '.join([r['caseNumber'], r['parties'], r['subject'], r['court'],
                         r['judges'], '، '.join(r['articles']), '، '.join(r['laws']),
                         r['summary']])
        rows.append((i, r['caseNumber'], r['parties'], r['subject'], r['court'], r['judges'],
                     '، '.join(r['articles']), '، '.join(r['laws']),
                     r['category'], r['summary'], r['fullContent'], r['length'], head))
        for a in r['articles']:
            art_counter[a] = art_counter.get(a, 0) + 1
        if i % 5000 == 0:
            print(f'  پردازش {i:,} ...')

    con.executemany(
        'INSERT INTO judgments (id, case_number, parties, subject, court, judges, '
        'articles, laws, category, summary, full_content, length, head) '
        'VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)', rows)
    con.executemany('INSERT INTO heads (id, head) VALUES (?,?)',
                     [(r[0], r[12]) for r in rows])
    con.executemany('INSERT INTO articles (article, cnt) VALUES (?,?)',
                     sorted(art_counter.items(), key=lambda x: -x[1]))
    con.executemany('INSERT INTO meta (key, value) VALUES (?,?)', [
        ('count', str(len(rows))),
        ('version', '3'),
        ('built', '2026-12-13'),
    ])
    con.commit()

    cats = dict(con.execute('SELECT category, COUNT(*) FROM judgments GROUP BY category'))
    print('دسته‌بندی‌ها:', cats)
    con.execute('VACUUM')
    con.commit()
    con.close()

    size = os.path.getsize(OUT_DB)
    with open(OUT_DB, 'rb') as fi, gzip.open(OUT_GZ, 'wb', compresslevel=9) as fo:
        while True:
            chunk = fi.read(1 << 20)
            if not chunk:
                break
            fo.write(chunk)
    print(f'{OUT_DB}: {size/1048576:.1f} MB')
    print(f'{OUT_GZ}: {os.path.getsize(OUT_GZ)/1048576:.1f} MB')
    os.remove(OUT_DB)


if __name__ == '__main__':
    main()
