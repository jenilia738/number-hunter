 # Number Hunt 🎯

A colorful, beginner-friendly number guessing game. The game logic is written in **Java**, and the interface uses **HTML, CSS and JavaScript**.

## 🎮 Live Demo

**[Play Number Hunt here](https://jenilia738.github.io/number-hunter/)**

## Features

- Random secret number with **Easy, Medium and Hard** levels
- "Too High!" and "Too Low!" hints, plus a hot-and-cold color glow
- A range bar that shrinks to the numbers still possible
- Attempt counter with a limited number of tries
- Odd/even **Hint** button (costs one try)
- **Best score** saved for each level
- Sound effects with a mute button
- Input validation for invalid entries
- Restart button, smooth animations, and a responsive layout for phone and desktop

## How to Play

1. Choose a level and press **Start game**.
2. Type a number and press **Guess**.
3. Follow the hints until you find the secret number in as few tries as you can.

## Run It Locally with Java

Requires Java 11 or newer.

```bash
java GameServer.java
```

Then open `http://localhost:8080` in your browser.

## Files

| File | Purpose |
|------|---------|
| `GameServer.java` | Java game logic and a small web server |
| `index.html` | Game interface (HTML, CSS, JavaScript) |

## Note

The live demo runs the same game rules in JavaScript, because GitHub Pages cannot run a Java server. Running `GameServer.java` locally uses the Java logic.
