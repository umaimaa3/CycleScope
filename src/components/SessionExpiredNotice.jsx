import { useState } from "react";
import { SESSION_EXPIRED_KEY } from "../services/apiClient";

// Shown after apiClient replaced an expired demo session, until it is dismissed
function SessionExpiredNotice() {
  const [visible, setVisible] = useState(
    () => sessionStorage.getItem(SESSION_EXPIRED_KEY) !== null
  );

  if (!visible) {
    return null;
  }

  function handleDismiss() {
    sessionStorage.removeItem(SESSION_EXPIRED_KEY);
    setVisible(false);
  }

  return (
    <div
      role="status"
      style={{
        display: "flex",
        alignItems: "center",
        justifyContent: "space-between",
        gap: "1rem",
        padding: "0.75rem 2rem",
        background: "#ede9fe",
        color: "#1e293b"
      }}
    >
      <span>Your demo session expired, so we started a new one with fresh sample data.</span>
      <button onClick={handleDismiss}>Dismiss</button>
    </div>
  );
}

export default SessionExpiredNotice;
