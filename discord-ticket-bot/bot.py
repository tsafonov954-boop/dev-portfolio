"""
Ticket Bot - a support-ticket system for Discord servers.

Features
- /setup-tickets posts a panel with an "Open ticket" button (admins only)
- Each ticket is a private channel: the member + your staff role
- Buttons inside the ticket: Claim, Close
- On close, a text transcript is saved to the log channel
- One open ticket per member, configurable in config.json

Run:  pip install -r requirements.txt
      set DISCORD_TOKEN in .env (or the environment), then: python bot.py
"""
import io
import json
import os
import datetime as dt
from pathlib import Path

import discord
from discord import app_commands
from discord.ext import commands

BASE = Path(__file__).parent
CONFIG_PATH = BASE / "config.json"
DEFAULT_CONFIG = {
    "staff_role_id": 0,
    "category_id": 0,
    "log_channel_id": 0,
    "max_open_per_user": 1,
    "panel_title": "Need help?",
    "panel_text": "Press the button below and our team will answer in a private channel.",
}


def load_config() -> dict:
    if CONFIG_PATH.exists():
        data = json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
        return {**DEFAULT_CONFIG, **data}
    CONFIG_PATH.write_text(json.dumps(DEFAULT_CONFIG, indent=2), encoding="utf-8")
    return dict(DEFAULT_CONFIG)


def load_dotenv(path: Path = BASE / ".env") -> None:
    if not path.exists():
        return
    for line in path.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#") and "=" in line:
            key, value = line.split("=", 1)
            os.environ.setdefault(key.strip(), value.strip().strip('"'))


CONFIG = load_config()
TOPIC_PREFIX = "ticket-owner:"


def ticket_owner_id(channel: discord.abc.GuildChannel) -> int | None:
    topic = getattr(channel, "topic", None) or ""
    if topic.startswith(TOPIC_PREFIX):
        try:
            return int(topic[len(TOPIC_PREFIX):].split()[0])
        except ValueError:
            return None
    return None


def is_staff(member: discord.Member) -> bool:
    if member.guild_permissions.manage_channels:
        return True
    return any(r.id == CONFIG["staff_role_id"] for r in member.roles)


async def build_transcript(channel: discord.TextChannel) -> discord.File:
    lines = [f"Transcript of #{channel.name} ({channel.guild.name})", ""]
    async for msg in channel.history(limit=None, oldest_first=True):
        stamp = msg.created_at.strftime("%Y-%m-%d %H:%M")
        text = msg.clean_content or ""
        if msg.attachments:
            text += " " + " ".join(a.url for a in msg.attachments)
        if msg.embeds and not text:
            text = "[embed] " + (msg.embeds[0].title or "")
        lines.append(f"[{stamp}] {msg.author.display_name}: {text}")
    data = io.BytesIO("\n".join(lines).encode("utf-8"))
    return discord.File(data, filename=f"{channel.name}.txt")


class TicketControls(discord.ui.View):
    """Buttons inside a ticket channel. Persistent across restarts."""

    def __init__(self):
        super().__init__(timeout=None)

    @discord.ui.button(label="Claim", style=discord.ButtonStyle.primary, custom_id="ticket:claim")
    async def claim(self, interaction: discord.Interaction, button: discord.ui.Button):
        if not is_staff(interaction.user):
            await interaction.response.send_message("Only staff can claim tickets.", ephemeral=True)
            return
        await interaction.response.send_message(f"{interaction.user.mention} is handling this ticket.")

    @discord.ui.button(label="Close", style=discord.ButtonStyle.danger, custom_id="ticket:close")
    async def close(self, interaction: discord.Interaction, button: discord.ui.Button):
        channel = interaction.channel
        owner = ticket_owner_id(channel)
        if not (is_staff(interaction.user) or interaction.user.id == owner):
            await interaction.response.send_message("You can't close this ticket.", ephemeral=True)
            return
        await interaction.response.send_message("Closing the ticket and saving a transcript...")
        log = interaction.guild.get_channel(CONFIG["log_channel_id"])
        if isinstance(log, discord.TextChannel):
            transcript = await build_transcript(channel)
            await log.send(
                f"Ticket `{channel.name}` closed by {interaction.user.mention} "
                f"(owner: <@{owner}>)",
                file=transcript,
            )
        await channel.delete(reason=f"Ticket closed by {interaction.user}")


class TicketPanel(discord.ui.View):
    """The public 'Open ticket' button. Persistent across restarts."""

    def __init__(self):
        super().__init__(timeout=None)

    @discord.ui.button(label="Open ticket", style=discord.ButtonStyle.success, custom_id="ticket:open")
    async def open_ticket(self, interaction: discord.Interaction, button: discord.ui.Button):
        guild = interaction.guild
        member = interaction.user
        category = guild.get_channel(CONFIG["category_id"])
        if not isinstance(category, discord.CategoryChannel):
            await interaction.response.send_message(
                "Tickets aren't set up yet: ask an admin to set category_id in config.json.",
                ephemeral=True,
            )
            return

        open_count = sum(1 for c in category.text_channels if ticket_owner_id(c) == member.id)
        if open_count >= CONFIG["max_open_per_user"]:
            await interaction.response.send_message("You already have an open ticket.", ephemeral=True)
            return

        overwrites = {
            guild.default_role: discord.PermissionOverwrite(view_channel=False),
            member: discord.PermissionOverwrite(view_channel=True, send_messages=True,
                                                attach_files=True, read_message_history=True),
            guild.me: discord.PermissionOverwrite(view_channel=True, send_messages=True,
                                                  manage_channels=True, read_message_history=True),
        }
        staff = guild.get_role(CONFIG["staff_role_id"])
        if staff:
            overwrites[staff] = discord.PermissionOverwrite(view_channel=True, send_messages=True,
                                                            read_message_history=True)

        number = dt.datetime.now().strftime("%m%d-%H%M%S")
        channel = await category.create_text_channel(
            name=f"ticket-{member.name}-{number}"[:90],
            overwrites=overwrites,
            topic=f"{TOPIC_PREFIX}{member.id}",
            reason=f"Ticket opened by {member}",
        )
        embed = discord.Embed(
            title="Ticket opened",
            description=f"Hi {member.mention}! Describe your issue and a staff member will reply here.",
            color=discord.Color.green(),
        )
        ping = staff.mention if staff else ""
        await channel.send(content=ping, embed=embed, view=TicketControls())
        await interaction.response.send_message(f"Your ticket: {channel.mention}", ephemeral=True)


class TicketBot(commands.Bot):
    def __init__(self):
        intents = discord.Intents.default()
        super().__init__(command_prefix="!", intents=intents)

    async def setup_hook(self):
        # Re-attach the buttons so they keep working after a restart.
        self.add_view(TicketPanel())
        self.add_view(TicketControls())
        await self.tree.sync()


bot = TicketBot()


@bot.tree.command(name="setup-tickets", description="Post the ticket panel in this channel")
@app_commands.default_permissions(manage_guild=True)
async def setup_tickets(interaction: discord.Interaction):
    embed = discord.Embed(title=CONFIG["panel_title"], description=CONFIG["panel_text"],
                          color=discord.Color.blurple())
    await interaction.channel.send(embed=embed, view=TicketPanel())
    await interaction.response.send_message("Panel posted.", ephemeral=True)


@bot.event
async def on_ready():
    print(f"Logged in as {bot.user} in {len(bot.guilds)} server(s)")


if __name__ == "__main__":
    load_dotenv()
    token = os.environ.get("DISCORD_TOKEN")
    if not token:
        raise SystemExit("Set DISCORD_TOKEN in .env or the environment first.")
    bot.run(token)
