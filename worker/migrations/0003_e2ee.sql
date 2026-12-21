-- End-to-end encryption: kunci publik per perangkat.
-- Server hanya menyimpan kunci PUBLIK. Kunci privat tidak pernah meninggalkan perangkat.
CREATE TABLE IF NOT EXISTS e2ee_devices (
  user_id TEXT NOT NULL,
  device_id TEXT NOT NULL,
  public_key TEXT NOT NULL,
  session_id TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  PRIMARY KEY (user_id, device_id),
  FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_e2ee_devices_session ON e2ee_devices(session_id);
