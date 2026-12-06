"""
PyForge machine-learning starter.

A complete, on-device ML workflow using only packages bundled with PyForge:

  1. load a CSV with pandas
  2. build features and labels
  3. train a small neural network from scratch with numpy
  4. report accuracy and mean squared error
  5. (optional) plot the training curve with matplotlib

Run it with the Play button. No internet or GPU required.

Tip: replace data/students.csv with your own file and adjust the columns
below. For deep learning at scale, author here and train on a remote GPU.
"""

from pathlib import Path
import os

HERE = Path(__file__).resolve().parent
SOURCE = HERE / "data" / "students.csv"
PLOT = HERE / "training.png"

# matplotlib needs a writable config directory on Android.
os.environ.setdefault("MPLCONFIGDIR", str(HERE / ".mpl"))
os.makedirs(os.environ["MPLCONFIGDIR"], exist_ok=True)

import numpy as np

try:
    import pandas as pd
except ImportError:
    raise SystemExit(
        "pandas is not installed yet.\n"
        "Open Packages ▸ Installed ▸ Optional ML extras and tap Install, "
        "then run this file again."
    )

try:
    import matplotlib

    matplotlib.use("Agg")
    import matplotlib.pyplot as plt

    HAVE_PLOT = True
except Exception:
    HAVE_PLOT = False


# --------------------------------------------------------------------- data
def load_dataset() -> pd.DataFrame:
    if SOURCE.exists():
        frame = pd.read_csv(SOURCE)
        print(f"Loaded {len(frame)} rows from {SOURCE.relative_to(HERE)}")
        return frame

    # Fallback so the demo always runs.
    print("Sample CSV missing; generating a synthetic dataset.")
    rng = np.random.default_rng(7)
    subjects = rng.choice(["Mathematics", "Physics"], size=240)
    base = np.where(subjects == "Mathematics", 78, 74)
    score = np.clip(base + rng.normal(0, 10, size=240), 0, 100)
    return pd.DataFrame({"name": [f"S{i}" for i in range(240)],
                         "subject": subjects,
                         "score": score.round().astype(int)})


frame = load_dataset()

# One-hot encode the subject and standardise the score as the label.
subject = pd.get_dummies(frame["subject"], prefix="subject").astype(float)
X = subject.to_numpy()
y = frame["score"].to_numpy(dtype=float).reshape(-1, 1) / 100.0

# A tiny 2-layer network: 2 -> 8 -> 1, tanh then linear.
rng = np.random.default_rng(42)
W1 = rng.normal(0, 0.5, size=(X.shape[1], 8))
b1 = np.zeros((1, 8))
W2 = rng.normal(0, 0.5, size=(8, 1))
b2 = np.zeros((1, 1))


def forward(features: np.ndarray):
    hidden = np.tanh(features @ W1 + b1)
    prediction = hidden @ W2 + b2
    return hidden, prediction


def train(epochs: int = 400, rate: float = 0.15):
    global W1, b1, W2, b2
    losses = []
    for epoch in range(epochs):
        hidden, prediction = forward(X)
        error = prediction - y
        loss = float(np.mean(error ** 2))
        losses.append(loss)

        # Backprop for mean squared error.
        grad_pred = 2.0 * error / X.shape[0]
        grad_W2 = hidden.T @ grad_pred
        grad_b2 = grad_pred.sum(axis=0, keepdims=True)
        grad_hidden = (grad_pred @ W2.T) * (1.0 - hidden ** 2)
        grad_W1 = X.T @ grad_hidden
        grad_b1 = grad_hidden.sum(axis=0, keepdims=True)

        W2 -= rate * grad_W2
        b2 -= rate * grad_b2
        W1 -= rate * grad_W1
        b1 -= rate * grad_b1

        if epoch % 100 == 0:
            print(f"epoch {epoch:>3}   loss {loss:.5f}")
    return losses


print("\nTraining a 2 -> 8 -> 1 network with numpy …")
losses = train()

_, predicted = forward(X)
predicted_scores = predicted.ravel() * 100.0
mse = float(np.mean((predicted_scores - frame["score"].to_numpy()) ** 2))
within_5 = float(np.mean(np.abs(predicted_scores - frame["score"].to_numpy()) <= 5) * 100)

print("\nResults")
print(f"  mean squared error : {mse:.2f}")
print(f"  predictions within 5 marks : {within_5:.1f}%")
print(f"  final training loss : {losses[-1]:.5f}")

# Per-subject average prediction vs actual.
report = frame.assign(predicted=predicted_scores.round(1))
print("\nSubject averages")
print(report.groupby("subject")[["score", "predicted"]].mean().round(1).to_string())

if HAVE_PLOT:
    plt.figure(figsize=(6, 4), dpi=140)
    plt.plot(losses, color="#3776AB", linewidth=2)
    plt.title("PyForge ML starter — training loss")
    plt.xlabel("epoch")
    plt.ylabel("MSE")
    plt.grid(alpha=0.3)
    plt.tight_layout()
    plt.savefig(PLOT)
    plt.close()
    print(f"\nSaved training curve to {PLOT.name} — open it from the Files tab.")
else:
    print("\nmatplotlib is not installed; skipping the plot.")

print("\nDone. Edit X/y above to point at your own data.")
