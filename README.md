# Computer Science ePortfolio

[Self-Assessment](#professional-self-assessment) · [Code Review](CS-499-Computer-Science-Capstone#code-review) · [Enhancement One](CS-499-Computer-Science-Capstone/Enhancement-One) · [Enhancement Two](CS-499-Computer-Science-Capstone/Enhancement-Two) · [Enhancement Three](CS-499-Computer-Science-Capstone/Enhancement-Three) · [Coursework](#coursework) · [Contact](#contact)

## Professional Self-Assessment

*You can also [download the self-assessment as a Word document](CS-499-Computer-Science-Capstone/Narratives/Randall_Matthew_CS499_7-1_Professional_Self-Assessment.docx).*

### Introduction

My name is Matthew Randall, and I am finishing my Bachelor of Science in Computer Science at Southern New Hampshire University in December 2026. Before this, I was an Army combat medic, and I have been delivering newspapers overnight since 2015. I have kept a 4.0 GPA while doing that job and going to school, and I think that says as much about how I work as any single project does. I am dependable, I learn quickly, and I will say so when I do not know something.

I am looking for a remote software development job where AI tools are part of the normal workflow, ideally somewhere that touches security or healthcare. When I started the program in January 2025, I expected to go into cybersecurity, but the classes where I built complete applications showed me that building software is the work I keep coming back to. I also published an Android game, Gloop Odyssey, on Google Play. Putting this portfolio together made me go back to projects I had considered finished, find what was wrong with them, and measure whether my changes actually helped.

### Collaborating in a Team

Most of my time as a medic was spent screening patients before their doctor's visits or helping a physician assistant with minor procedures in an aid station. My part was getting the information right and documented, because the next person was relying on it. I think about code the same way, since whoever works on it after me only has what I left behind. That is why I put effort into comments that explain why something was done, tests another developer can run, and setup instructions that do not depend on me being there. More recently, I had two fixes merged into an open source project called [unslop-anything](https://github.com/erkamyaman/unslop-anything), where I had to work within code other people had written. The code review in this portfolio comes from the same habit, because I walk through what each program does and what I would change before changing any of it.

### Communicating with Stakeholders

My wife is not very tech savvy, so when I was explaining to her what a repository is, I left out the technical terms and compared it to something she already knew. I told her to picture a shared project folder that remembers every change anyone has ever made to it, including who made it, when, and why. If something breaks, you can go back to a version that worked, and other people can work on their own copy without messing up the original. Once she could picture it as a folder with a memory, it made a lot more sense to her than if I had started with words like "commit" and "branch." I tried to do the same thing in my software security class, where I wrote a report for a fictional financial company that needed to understand what was wrong with its software and what I had done about it.

### Data Structures and Algorithms

My data structures and algorithms class taught me to ask how a program will behave as its data grows, and to compare options with Big O analysis before choosing one. What I have added to that since is measuring. In this portfolio, I timed the old and new versions of my code side by side, and on ten years of simulated entries, finding a record by its ID went from about 1.5 microseconds to 11 nanoseconds. Nobody would notice that difference at that size, and I say so in the write-up, because the real benefit is that the new version stays fast as the data grows.

### Software Engineering and Databases

The class that changed how I work the most was software testing. I put together 99 JUnit tests across three services, and it got me thinking about what would break something instead of just checking that it works when everything goes right. Now I look at the edge cases and blank inputs before I call something done.

With databases, what clicked for me was letting the database do the filtering instead of pulling everything into Python and sorting it out there. I was working on a dashboard with about 10,000 animal shelter records, and every search was reading all of them, even though the water rescue filter only needed 23.

### Security

Working in healthcare showed me how much private information people hand over and how much they trust you with it, and that is what drew me to security. Then, in my software security class, I ran a dependency scan on a project and 13 of the 49 libraries had known vulnerabilities, all of them from the framework and not the code written on top of it. That showed me how much risk can come from code you did not write yourself. Now I think about security from the start, with things like hashing passwords and giving database accounts only the access they need.

### How the Artifacts Fit Together

The portfolio starts with a [code review video](CS-499-Computer-Science-Capstone#code-review), where I go through the original programs and explain what I planned to change. The three enhancements that follow use two of those programs. The first two build on Scalable, an Android app I wrote in Java for tracking weight. [Enhancement One](CS-499-Computer-Science-Capstone/Enhancement-One) reorganizes the app so its screens, logic, and database code are separate, and it closes security gaps such as unlimited password guesses. [Enhancement Two](CS-499-Computer-Science-Capstone/Enhancement-Two) changes how the app stores and searches a user's history and adds a trend line with a projected goal date. [Enhancement Three](CS-499-Computer-Science-Capstone/Enhancement-Three) moves to Python and MongoDB with the Grazioso Salvare dashboard, which helps a fictional client find dogs to train for search and rescue, and it covers the database side with indexes, data validation, and limited accounts.

Together they show the way I like to work, which is to understand what is already there, plan the change, build it in stages, and test it before I trust it. Each one includes the code before and after, the results I measured or tested, and what I learned along the way.

### AI Usage Disclosure

The experiences and opinions in this self-assessment are mine. I wrote them out in my own words first, and then used Claude, an AI assistant made by Anthropic, to help draft and edit the final version. Each enhancement has its own disclosure that explains how I used AI on that project.

## The Portfolio

| | What it shows | Original project |
|---|---|---|
| **[Code Review](CS-499-Computer-Science-Capstone#code-review)** | A 34-minute video walking through the original programs and the changes I planned | Both projects |
| **[Enhancement One: Software Design and Engineering](CS-499-Computer-Science-Capstone/Enhancement-One)** | Restructuring an Android app, with 89 unit tests and stronger sign-in security | [Scalable](CS-360-Mobile-Architecture-and-Programming), Java and SQLite |
| **[Enhancement Two: Algorithms and Data Structures](CS-499-Computer-Science-Capstone/Enhancement-Two)** | Faster lookups, measured on ten years of simulated data, and a new trend line | [Scalable](CS-360-Mobile-Architecture-and-Programming), Java and SQLite |
| **[Enhancement Three: Databases](CS-499-Computer-Science-Capstone/Enhancement-Three)** | Searches that read 23 records instead of 9,999, with validation and read-only access | [Grazioso Salvare dashboard](CS-340-Client-Server-Development), Python and MongoDB |

## Coursework

The repository also holds my work from the rest of the program, organized by course. Each folder has its own README and project files.

- [CS 210 – Programming Languages](CS-210-Programming-Languages) (Completed)
- [CS 230 – Operating Platforms](CS-230-Operating-Platforms) (Completed)
- [CS 250 – Software Development Lifecycle](CS-250-Software-Development-Lifecycle) (Completed)
- [CS 255 – System Analysis and Design](CS-255-System-Analysis-and-Design) (Completed)
- [CS 300 – Data Structures and Algorithms: Analysis and Design](CS-300-DSA-Analysis-and-Design) (Completed)
- [CS 305 – Software Security](CS-305-Software-Security) (Completed)
- [CS 320 – Software Testing, Automation QA](CS-320-Software-Test-Automation-QA) (Completed)
- [CS 330 – Computer Graphics and Visualization](CS-330-Comp-Graphic-and-Visualization) (Completed)
- [CS 340 – Client/Server Development](CS-340-Client-Server-Development) (Completed)
- [CS 360 – Mobile Architecture and Programming](CS-360-Mobile-Architecture-and-Programming) (Completed)
- [CS 370 – Current/Emerging Trends in Computer Science](CS-370-Current-Emerging-Trends-in-CS) (Completed)
- [CS 465 – Full Stack Development](CS-465-Full-Stack-Development) (In Progress, with the code kept in a separate private repository while the course is underway)
- [CS 499 – Computer Science Capstone](CS-499-Computer-Science-Capstone) (In Progress)

### Skills From the Program

- Object‑oriented programming (C++, Java, Python, JavaScript)
- System analysis and UML modeling
- Data structures, algorithms, and performance considerations
- Secure coding practices and vulnerability analysis
- Software testing and automation
- Database design with SQL and NoSQL (MongoDB, aggregation pipelines)
- Client/server architecture and data-access layer design
- Android app development with Java, SQLite, and Material Design
- Reinforcement learning and neural networks (deep Q-learning with TensorFlow/Keras)
- Web, mobile, and full‑stack development
- Agile methodology and team communication
- Technical documentation and professional communication

## Contact

[LinkedIn](https://www.linkedin.com/in/matthew-randall-704ba5217) · [GitHub](https://github.com/mrandall326)
