"""Cross-check the two public Ground Zero registers and the dedicated references page."""
import re
import unittest
from collections import Counter
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


class GroundZeroRegisterTest(unittest.TestCase):
    def test_tracker_totals_match_actual_rules(self):
        text = (ROOT / 'docs/ground-zero-suivi.md').read_text(encoding="utf-8")
        states = ('Vérifié', 'Partiel', 'À vérifier', 'À réaliser')
        all_ids = []
        total = Counter()
        for section in re.split(r'^## ', text, flags=re.M):
            rules = re.findall(r'^- \[([ x])\] \*\*(\d+) · (.*?)\*\*', section, re.M)
            if not rules:
                continue
            counts = Counter()
            for mark, number, state in rules:
                all_ids.append(int(number))
                self.assertIn(state, states)
                self.assertEqual(mark == 'x', state == 'Vérifié', number)
                counts[state] += 1
            total.update(counts)
            name = section.splitlines()[0]
            row = next(line for line in text.splitlines() if line.startswith('| [' + name + ']'))
            self.assertListEqual([int(n) for n in row.split('|')[2:-1]],
                                 [counts[s] for s in states] + [len(rules)], name)
        self.assertListEqual(sorted(all_ids), list(range(1, max(all_ids)+1)))
        row = next(line for line in text.splitlines() if line.startswith('| **Ensemble**'))
        self.assertListEqual([int(n) for n in row.split('|')[2:-1]],
                             [total[s] for s in states] + [len(all_ids)])

    def test_refonte_dependencies_and_evidence(self):
        text = (ROOT / 'docs/ground-zero-refonte.md').read_text(encoding="utf-8")
        rows = [line.strip('| ').split(' | ') for line in text.splitlines()
                if re.match(r'^\| [A-Z]\d\d ', line)]
        ids = {row[0] for row in rows}
        self.assertEqual(len(ids), len(rows))
        self.assertIn('P00', ids)
        for key, priority, dependencies, criterion, state, evidence in rows:
            self.assertRegex(priority, '^P[012]$')
            self.assertTrue(criterion and evidence, key)
            self.assertIn(state, ('à étudier','bloqué','planifié','en cours','vérifié'))
            self.assertNotIn(key, dependencies)
            for dep in dependencies.split(', '):
                if dep != '—':
                    self.assertIn(dep, ids, key)

    def test_source_links_have_a_review_status(self):
        page = ROOT / 'site/src/content/docs/guides/sources-estuaire.md'
        links = re.findall(r'^- (\d+) · \[.+?\]\((https://\S+)\) — (.+)$',
                           page.read_text(encoding="utf-8"), re.M)
        self.assertGreaterEqual(len(links), 157)
        self.assertEqual([int(n) for n, url, status in links], list(range(1, len(links)+1)))
        self.assertEqual(len(links), len({url for n, url, status in links}))
