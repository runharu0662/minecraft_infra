import importlib.util
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parent.parent
spec = importlib.util.spec_from_file_location('release_validation', ROOT/'scripts/validate-repository.py')
validation = importlib.util.module_from_spec(spec)
spec.loader.exec_module(validation)

class ReleaseSafety(unittest.TestCase):
    def test_operational_paths_are_rejected(self):
        for name in ['.env', '.env.production', 'data/server.properties', 'backups/world.tar', 'secrets/rcon_password', 'test-data/imported-world/level.dat', 'integration-private/key', 'server-mods/server-rankings/build/libs/server-rankings.jar', 'crash-latest.txt']:
            with self.subTest(name=name), self.assertRaises(ValueError):
                validation.validate_path(Path(name))

if __name__ == '__main__':
    unittest.main()
