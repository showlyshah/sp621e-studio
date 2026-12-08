import tempfile
import unittest
from pathlib import Path
from analyze_sp621e_image import analyze, entropy, ranges


class AnalyzerTests(unittest.TestCase):
    def test_entropy(self):
        self.assertEqual(entropy(b""), 0.0)
        self.assertEqual(entropy(bytes([0xFF]) * 32), 0.0)

    def test_ranges(self):
        self.assertEqual(ranges(bytes([255, 1, 2, 255, 3])), [
            {"start": 1, "end": 2, "non_fill_bytes": 2},
            {"start": 4, "end": 4, "non_fill_bytes": 1},
        ])

    def test_marker_and_size(self):
        content = bytes([255]) * 16 + b"V%d.%d.%d%c" + bytes([255]) * 8
        with tempfile.TemporaryDirectory() as tmp:
            p = Path(tmp) / "sample.bin"
            p.write_bytes(content)
            result = analyze(p)
        self.assertEqual(result["size_bytes"], len(content))
        self.assertTrue(any(x["match"] == "V%d.%d.%d%c" for x in result["known_marker_hits"]))


if __name__ == "__main__":
    unittest.main()
