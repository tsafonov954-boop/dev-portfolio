# Ticket Bot for Discord

A support-ticket system for any Discord server, written in Python (discord.py 2).

**What it does**
- `/setup-tickets` posts a panel with an **Open ticket** button
- Each ticket is a private channel visible only to the member and your staff role
- **Claim** and **Close** buttons inside every ticket
- On close, a full text transcript goes to your log channel
- Limit of open tickets per member, buttons keep working after a restart

**Setup (5 minutes)**
1. Create a bot at discord.com/developers, copy its token, invite it with the `bot` and `applications.commands` scopes and the Manage Channels permission.
2. `pip install -r requirements.txt`
3. Copy `.env.example` to `.env` and paste the token.
4. Run `python bot.py` once (it creates `config.json`), fill in your staff role, ticket category and log channel ids (see `config.example.json`), restart.
5. In the channel where the panel should live, type `/setup-tickets`.

Custom versions on request: forms before opening, ticket categories, ratings after close, web dashboard.
