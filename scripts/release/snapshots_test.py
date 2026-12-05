import re
import shutil
import tempfile
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

import snapshots

SOURCE = Path(__file__).resolve().parents[2]
POMS = ('pom.xml', *(f'{m}/pom.xml' for m in snapshots.MODULE_DIRS))
REACTOR = r'(<artifactId>census-parent</artifactId>\s*<version>)[^<]+(</version>)'


class SnapshotTests(unittest.TestCase):
    def test_context_rejects_release_paths_forks_and_moved_sha(self):
        sha = 'a' * 40
        good = ['workflow_dispatch', snapshots.REPOSITORY, 'refs/heads/develop', sha, sha]
        snapshots.validate_context(*good)
        for index, value in ((0, 'push'), (1, 'fork/repo'), (2, 'refs/heads/main'),
                             (2, 'refs/heads/release/1.2.3'), (2, 'refs/tags/v1.2.3'),
                             (3, 'b' * 40), (3, 'bad')):
            bad = good.copy()
            bad[index] = value
            with self.assertRaises(ValueError):
                snapshots.validate_context(*bad)

    def fixture(self, root, version, tag):
        """Copy the live reactor POMs, then pin them to a synthetic version independent of the live one."""
        for name in POMS:
            target = root / name
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(SOURCE / name, target)
            text, count = re.subn(REACTOR, lambda m: m[1] + version + m[2], target.read_text(), count=1)
            self.assertEqual(count, 1, name)
            if name == 'pom.xml':
                text, count = re.subn(r'(<scm>.*?<tag>)[^<]*(</tag>)', lambda m: m[1] + tag + m[2], text,
                                      count=1, flags=re.S)
                self.assertEqual(count, 1)
            target.write_text(text)

    def snapshot_of(self, root):
        return {p.relative_to(root): p.read_bytes() for p in root.rglob('pom.xml')}

    def test_live_reactor_is_an_accepted_snapshot_source(self):
        # Develop CI must keep passing both before the first release and after the next-SNAPSHOT bump.
        source, snapshot = snapshots.source_version(SOURCE / 'pom.xml')
        snapshots.reactor_versions(SOURCE, source)
        self.assertTrue(snapshot.endswith('-SNAPSHOT'))

    def test_prepare_changes_only_reactor_versions_and_development_scm(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.fixture(root, '7.8.9', 'v7.8.9')
            before = {p.relative_to(root): p.read_text() for p in root.rglob('pom.xml')}
            version = snapshots.prepare(root)
            self.assertEqual(version, '7.8.9-SNAPSHOT')
            snapshots.reactor_versions(root, version)
            for relative, source in before.items():
                restored = (root / relative).read_text().replace('7.8.9-SNAPSHOT', '7.8.9')
                if str(relative) == 'pom.xml':
                    restored = restored.replace('<tag>HEAD</tag>', '<tag>v7.8.9</tag>')
                self.assertEqual(source, restored)
            with self.assertRaises(ValueError):
                snapshots.release_version(root / 'pom.xml')

    def test_develop_already_on_next_snapshot_is_published_unchanged(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.fixture(root, '7.8.10-SNAPSHOT', 'HEAD')
            before = self.snapshot_of(root)
            self.assertEqual(snapshots.source_version(root / 'pom.xml'), ('7.8.10-SNAPSHOT', '7.8.10-SNAPSHOT'))
            self.assertEqual(snapshots.prepare(root), '7.8.10-SNAPSHOT')
            self.assertEqual(before, self.snapshot_of(root))
            snapshots.reactor_versions(root, '7.8.10-SNAPSHOT')

    def test_inconsistent_version_and_scm_tag_are_rejected(self):
        for version, tag in (('7.8.10-SNAPSHOT', 'v7.8.10'), ('7.8.10-SNAPSHOT', 'v7.8.9'),
                             ('7.8.9', 'HEAD'), ('7.8.9', 'v7.8.8'), ('7.8-SNAPSHOT', 'HEAD'),
                             ('7.8.10-rc1-SNAPSHOT', 'HEAD')):
            with tempfile.TemporaryDirectory() as temp, self.subTest(version=version, tag=tag):
                root = Path(temp)
                self.fixture(root, version, tag)
                before = self.snapshot_of(root)
                with self.assertRaises(ValueError):
                    snapshots.prepare(root)
                self.assertEqual(before, self.snapshot_of(root))

    def test_snapshot_source_requires_project_group(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            self.fixture(root, '7.8.10-SNAPSHOT', 'HEAD')
            pom = root / 'pom.xml'
            tree = ET.parse(pom)
            tree.getroot().find('m:groupId', snapshots.NS).text = 'org.example'
            tree.write(pom)
            with self.assertRaises(ValueError):
                snapshots.source_version(pom)

    def test_mixed_parent_rejected_before_any_rewrite(self):
        for version, tag in (('7.8.9', 'v7.8.9'), ('7.8.10-SNAPSHOT', 'HEAD')):
            with tempfile.TemporaryDirectory() as temp, self.subTest(version=version):
                root = Path(temp)
                self.fixture(root, version, tag)
                bad = root / 'census-core/pom.xml'
                bad.write_text(re.sub(REACTOR, lambda m: m[1] + '0.0.1' + m[2], bad.read_text(), count=1))
                before = self.snapshot_of(root)
                with self.assertRaises(ValueError):
                    snapshots.prepare(root)
                self.assertEqual(before, self.snapshot_of(root))


if __name__ == '__main__':
    unittest.main()
