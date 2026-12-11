#!/usr/bin/env python3
"""
Build hierarchical category mapping from article numbers for Iranian law.
Creates a categories table and maps judgment_articles to category paths.
"""
import sqlite3
import gzip
import shutil
import os

DB_PATH = "judgments.db"
DB_GZ_PATH = "app/src/main/assets/judgments.db.gz"

# ---------------------------------------------------------------------------
# Hierarchical category tree for Iranian law
# Format: (category_id, parent_id, name, description, article_ranges)
# article_ranges: list of (min, max) or specific numbers for Civil Code
# ---------------------------------------------------------------------------
CATEGORIES = [
    # Level 1: Main branches
    (1, None, "حقوق مدنی (Civil Law)", "قوانین مربوط به روابط خصوصی بین افراد و kişىها", []),
    (2, None, "حقوق کیفری (Criminal Law)", "قوانین مربوط به جرائم و مجازات‌ها", []),
    (3, None, "حقوق اداری (Administrative Law)", "قوانین مربوط بهekar الدولة و روابط اداری", []),
    (4, None, "حقوق تجاری (Commercial Law)", "قوانین مربوط به تجارت و شرکت‌ها", []),
    (5, None, "حقوق خانواده (Family Law)", "قوانین مربوط به ازدواج، طلاق، ارث وطفال", []),
    (6, None, "حقوق منافع عمومی (Public Law)", "قوانین مربوط به Stato و منافع عمومی", []),
    (7, None, "سایر (Other)", "راه‌هایی که در دسته‌بندی‌های بالا قرار نمی‌گیرند", []),

    # Level 2 under Civil (1)
    (10, 1, "تعهدات و عقود (Obligations & Contracts)", "قرارداد‌ها، تعهدات و responsabilیت مدنی", []),
    (11, 1, "ملكية و Rights واقعی (Property Rights)", "ملكية، posse، حق عبور، حقوق 실ی", []),
    (12, 1, "مسئولیت مدنی (Civil Liability)", "ضرر، جبران، مسئولیت مدنی", []),

    # Level 2 under Criminal (2)
    (20, 2, "جرائم علیه جان و جسم (Crimes against Person)", "قتل، ضرب و جرح، ضرب و جرح موتهات", []),
    (21, 2, "جرائم علیه مال (Crimes against Property)", "سرقت،突، جعل، کلاهبرداری", []),
    (22, 2, "جرائم علیه نظم عام و امنیت (Crimes against Public Order)", "افتراء، Ahmaq، اختلالات عمومی", []),

    # Level 2 under Administrative (3)
    (30, 3, "دادگه‌های اداری (Administrative Courts)", "دیوان عدالت اداری،ება اداری", []),

    # Level 3 under Obligations (10) - Civil Code article ranges
    (100, 10, "قراردادها (Contracts)", "قرارداد فروش، اجاره، قرض الحسنه،和平", [(187, 700)]),
    (101, 10, "مسئولیت تعاقدی (Contractual Liability)", "ناشنasi contratto، تأخير انجام عهد", [(700, 900)]),
    (102, 10, "ضمانت‌ها و وكالت (Guarantees & Agency)", "ضمانت، وكالت، كفالت", [(900, 1100)]),

    # Level 3 under Property (11)
    (110, 11, "ملكية عقاری (Real Property)", "ملكية زمین، بنساء، droits réals", [(1100, 1300)]),
    (111, 11, "مLoginiz Personal (Personal Property)", "موجودات منقول، Macintosh", [(1300, 1500)]),

    # Level 3 under Family (5) - separate main branch actually
    (50, 5, "ازدواج و طلاق (Marriage & Divorce)", "عقد marriages، طلاق، نفقه", []),
    (51, 5, "وراثت و ارث (Inheritance)", "وارثان، ميراث، وصيت", []),
]

# Specific article number mappings for well-known articles
# article_no -> category_id (leaf category)
ARTICLE_TO_CATEGORY = {}

# Civil Code (civil obligations): arts 187-1300 roughly
for a in range(187, 701):
    ARTICLE_TO_CATEGORY[str(a)] = 100  # Contracts
for a in range(701, 901):
    ARTICLE_TO_CATEGORY[str(a)] = 101  # Contractual liability
for a in range(901, 1101):
    ARTICLE_TO_CATEGORY[str(a)] = 102  # Guarantees
for a in range(1101, 1301):
    ARTICLE_TO_CATEGORY[str(a)] = 110  # Real property
for a in range(1301, 1501):
    ARTICLE_TO_CATEGORY[str(a)] = 111  # Personal property

# Penal Code: crimes against person (arts ~200-400)
for a in range(200, 401):
    ARTICLE_TO_CATEGORY[str(a)] = 20  # Crimes against person
# Crimes against property (arts ~400-550)
for a in range(401, 551):
    ARTICLE_TO_CATEGORY[str(a)] = 21  # Crimes against property
# Crimes against public order (arts ~550-750)
for a in range(551, 751):
    ARTICLE_TO_CATEGORY[str(a)] = 22  # Crimes against public order

# Civil Procedure (arts ~1-500): map to procedural
for a in range(1, 187):
    ARTICLE_TO_CATEGORY[str(a)] = 10  # General obligations/procedure

# Family/Inheritance articles in Civil Code (~1000-1300 already covered above by property ranges;
# but we'll add specific family ranges)
for a in range(1000, 1101):
    ARTICLE_TO_CATEGORY[str(a)] = 50  # Marriage/divorce
for a in range(801, 901):
    ARTICLE_TO_CATEGORY[str(a)] = 51  # Inheritance

# Map laws column to top-level categories when article mapping fails
LAW_TO_CATEGORY = {
    "مدنی": 1, "قوانین مدنی": 1, "حقوق مدنی": 1,
    "مجازات": 2, "حقوق کیفری": 2, "قانون مجازات": 2,
    "اداری": 3, "حقوق اداری": 3, "دیوان عدالت": 3,
    "تجاری": 4, "حقوق تجاری": 4, "شرکت": 4,
    "خانواده": 5, "حقوق خانواده": 5,
}

def map_article_to_category(article_no):
    """Map an article number to its leaf category ID."""
    return ARTICLE_TO_CATEGORY.get(str(article_no), None)

def map_law_to_category(law_text):
    """Map law name to top-level category."""
    if not law_text:
        return None
    law_lower = law_text.lower()
    for key, cat_id in LAW_TO_CATEGORY.items():
        if key.lower() in law_lower:
            return cat_id
    return None


def main():
    if not os.path.exists(DB_PATH):
        print(f"ERROR: {DB_PATH} not found. Run parse_excel.py first.")
        return

    # Decompress if needed - we work on the uncompressed DB
    conn = sqlite3.connect(DB_PATH)
    cur = conn.cursor()

    # Create categories table
    cur.execute("DROP TABLE IF EXISTS categories")
    cur.execute("""
        CREATE TABLE categories (
            id INTEGER PRIMARY KEY,
            parent_id INTEGER,
            name TEXT NOT NULL,
            description TEXT,
            level INTEGER DEFAULT 0,
            FOREIGN KEY (parent_id) REFERENCES categories(id)
        )
    """)

    # Insert categories
    for cat_id, parent_id, name, desc, _ in CATEGORIES:
        level = 0 if parent_id is None else 1
        # Compute level properly
        if parent_id is not None:
            # Find parent level
            cur.execute("SELECT level FROM categories WHERE id=?", (parent_id,))
            prow = cur.fetchone()
            level = (prow[0] if prow else 0) + 1
        cur.execute(
            "INSERT INTO categories (id, parent_id, name, description, level) VALUES (?, ?, ?, ?, ?)",
            (cat_id, parent_id, name, desc, level)
        )

    # Create article-to-category mapping table
    cur.execute("DROP TABLE IF EXISTS article_categories")
    cur.execute("""
        CREATE TABLE article_categories (
            article_no TEXT PRIMARY KEY,
            category_id INTEGER,
            FOREIGN KEY (category_id) REFERENCES categories(id)
        )
    """)

    # Insert mappings
    for art_no, cat_id in ARTICLE_TO_CATEGORY.items():
        cur.execute(
            "INSERT OR IGNORE INTO article_categories (article_no, category_id) VALUES (?, ?)",
            (art_no, cat_id)
        )

    # Create judgment-to-category mapping (via judgment_articles join)
    cur.execute("DROP TABLE IF EXISTS judgment_categories")
    cur.execute("""
        CREATE TABLE judgment_categories (
            judgment_id INTEGER,
            category_id INTEGER,
            PRIMARY KEY (judgment_id, category_id),
            FOREIGN KEY (judgment_id) REFERENCES judgments(id),
            FOREIGN KEY (category_id) REFERENCES categories(id)
        )
    """)

    # Populate judgment_categories from judgment_articles + article_categories
    cur.execute("""
        INSERT OR IGNORE INTO judgment_categories (judgment_id, category_id)
        SELECT ja.judgment_id, ac.category_id
        FROM judgment_articles ja
        JOIN article_categories ac ON ja.article_no = ac.article_no
    """)

    # Also map judgments by laws column if no article mapping
    cur.execute("""
        SELECT id, laws FROM judgments
        WHERE id NOT IN (SELECT judgment_id FROM judgment_categories)
    """)
    for jid, laws in cur.fetchall():
        cat_id = map_law_to_category(laws)
        if cat_id:
            # Find leaf child of this category
            cur.execute("SELECT id FROM categories WHERE parent_id=? LIMIT 1", (cat_id,))
            child = cur.fetchone()
            target_cat = child[0] if child else cat_id
            cur.execute(
                "INSERT OR IGNORE INTO judgment_categories (judgment_id, category_id) VALUES (?, ?)",
                (jid, target_cat)
            )

    conn.commit()

    # Stats
    cur.execute("SELECT COUNT(*) FROM categories")
    print(f"Categories created: {cur.fetchone()[0]}")
    cur.execute("SELECT COUNT(*) FROM article_categories")
    print(f"Article-category mappings: {cur.fetchone()[0]}")
    cur.execute("SELECT COUNT(*) FROM judgment_categories")
    print(f"Judgment-category mappings: {cur.fetchone()[0]}")
    cur.execute("SELECT COUNT(DISTINCT judgment_id) FROM judgment_categories")
    print(f"Judgments with category: {cur.fetchone()[0]}")

    # Show top categories by judgment count
    print("\n=== Top categories by judgment count ===")
    cur.execute("""
        SELECT c.id, c.name, COUNT(DISTINCT jc.judgment_id) as jcount
        FROM categories c
        LEFT JOIN judgment_categories jc ON c.id = jc.category_id
        GROUP BY c.id
        ORDER BY jcount DESC
        LIMIT 20
    """)
    for row in cur.fetchall():
        print(f"  {row[2]:6d}  [{row[0]}] {row[1]}")

    conn.close()

    # Compress back to .gz
    print(f"\nCompressing to {DB_GZ_PATH}...")
    os.makedirs(os.path.dirname(DB_GZ_PATH), exist_ok=True)
    with open(DB_PATH, 'rb') as f_in:
        with gzip.open(DB_GZ_PATH, 'wb', compresslevel=9) as f_out:
            shutil.copyfileobj(f_in, f_out)

    db_size = os.path.getsize(DB_PATH) / 1024 / 1024
    gz_size = os.path.getsize(DB_GZ_PATH) / 1024 / 1024
    print(f"DB size: {db_size:.1f} MB, GZ size: {gz_size:.1f} MB")
    print("Done!")

if __name__ == '__main__':
    main()
PYEOF