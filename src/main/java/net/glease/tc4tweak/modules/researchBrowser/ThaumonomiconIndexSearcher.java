package net.glease.tc4tweak.modules.researchBrowser;

import java.util.*;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent;
import net.glease.tc4tweak.ConfigurationHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.client.event.GuiOpenEvent;
import net.minecraftforge.client.event.GuiScreenEvent;
import net.minecraftforge.common.MinecraftForge;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
import thaumcraft.api.ThaumcraftApiHelper;
import thaumcraft.api.research.ResearchCategories;
import thaumcraft.api.research.ResearchCategoryList;
import thaumcraft.api.research.ResearchItem;
import thaumcraft.api.research.ResearchPage;
import thaumcraft.client.gui.GuiResearchRecipe;
import thaumcraft.client.lib.UtilsFX;
import thaumcraft.common.config.ConfigItems;

/**
 * Adapted from
 * <a href="https://github.com/GTNewHorizons/WitchingGadgets/blob/1.2.13-GTNH/src/main/java/witchinggadgets/client/ThaumonomiconIndexSearcher.java">Witching Gadgets</a>
 * Credit to BluSunrize for originally creating this class.
 * Slightly modified to adapt to research browser scaling functionality of this mod.
 */
public class ThaumonomiconIndexSearcher {
    public static ThaumonomiconIndexSearcher instance;
    private static GuiTextField thaumSearchField;
    private static int listDisplayOffset = 0;
    private static String searchCategory;
    private static List<SearchQuery> searchResults = new ArrayList<>();

    public static void init() {
        instance = new ThaumonomiconIndexSearcher();
        MinecraftForge.EVENT_BUS.register(instance);
        FMLCommonHandler.instance().bus().register(instance);
    }

    static int getResultDisplayAreaWidth(GuiScreen gui) {
        return Math.min(gui.width - getResultDisplayAreaX(gui), 224);
    }

    private static int getResultDisplayAreaX(GuiScreen gui) {
        return gui.width / 2 + ConfigurationHandler.INSTANCE.getBrowserWidth() / 2 + (ResearchCategories.researchCategories.size() > BrowserPaging.getTabPerSide() ? 24 : 0);
    }

    private static void buildEntryList(String query) {
        if (query == null || query.isEmpty()) {
            searchResults.clear();
            return;
        }
        query = query.toLowerCase();
        List<SearchQuery> valids = new ArrayList<>();
        Set<String> keys;
        if (searchCategory != null && !searchCategory.isEmpty())
            keys = ResearchCategories.getResearchList(searchCategory).research.keySet();
        else {
            keys = new HashSet<>();
            for (ResearchCategoryList cat : ResearchCategories.researchCategories.values())
                keys.addAll(cat.research.keySet());
        }

        Set<SearchQuery> recipeBased = new HashSet<>();
        Set<String> usedResearches = new HashSet<>();
        for (String key : keys)
            if (key != null && !key.isEmpty() && ResearchCategories.getResearch(key) != null && ThaumcraftApiHelper.isResearchComplete(Minecraft.getMinecraft().thePlayer.getCommandSenderName(), key)) {
                if (ResearchCategories.getResearch(key).getName().startsWith("tc.research_name"))
                    continue;
                recipeBased.clear();
                ResearchPage[] pages = ResearchCategories.getResearch(key).getPages();
                if (pages != null)
                    for (ResearchPage page : pages) {
                        if (page.recipeOutput != null && page.recipeOutput.getDisplayName().toLowerCase().contains(query)) {
                            String dn;
                            if (page.recipeOutput.getItem() == ConfigItems.itemGolemCore) {
                                StringBuilder sb = new StringBuilder();
                                for (Object info : page.recipeOutput.getTooltip(Minecraft.getMinecraft().thePlayer, false))
                                    sb.append(info).append(" ");
                                dn = sb.toString();
                            } else {
                                dn = page.recipeOutput.getDisplayName();
                            }
                            if (!usedResearches.contains(dn)) {
                                recipeBased.add(new SearchQuery(key, "Item: " + dn));
                                usedResearches.add(dn);
                            }
                        }
                    }
                boolean rAdded = false;
                if (recipeBased.size() <= 1) {
                    if (!usedResearches.contains(ResearchCategories.getResearch(key).getName()))
                        if (key.toLowerCase().contains(query) || ResearchCategories.getResearch(key).getName().toLowerCase().contains(query)) {
                            valids.add(new SearchQuery(key, null));
                            usedResearches.add(ResearchCategories.getResearch(key).getName());
                            rAdded = true;
                        }
                }
                if (!rAdded)
                    valids.addAll(recipeBased);
            }
        valids.sort(ResearchSorter.instance);
        searchResults = valids;
    }

    @SubscribeEvent
    public void onGuiInit(GuiScreenEvent.InitGuiEvent.Post event) {
        searchResults.clear();
        if (ConfigurationHandler.INSTANCE.isAddResearchSearch() && event.gui.getClass().getName().endsWith("GuiResearchBrowser")) {
            int width = ConfigurationHandler.INSTANCE.getBrowserWidth();
            int height = ConfigurationHandler.INSTANCE.getBrowserHeight();
            thaumSearchField = new GuiTextField(event.gui.mc.fontRenderer, event.gui.width / 2, event.gui.height / 2 - height / 2 + 5, Math.min(width / 2 - 20, 120), 13);
            thaumSearchField.setTextColor(-1);
            thaumSearchField.setDisabledTextColour(-1);
            thaumSearchField.setEnableBackgroundDrawing(false);
            thaumSearchField.setMaxStringLength(40);
            Keyboard.enableRepeatEvents(true);
        }
    }

    /**
     * Called from {@link thaumcraft.client.gui.GuiResearchBrowser#mouseClicked(int, int, int)} via
     * {@code ASMCallhook.onResearchBrowserMouseClicked}.
     */
    public static void onMouseClicked(GuiScreen gui, int mx, int my, int button) {
        if (thaumSearchField == null)
            return;
        thaumSearchField.mouseClicked(mx, my, button);
        if (thaumSearchField.isFocused() && button == 1) {
            thaumSearchField.setText("");
            searchResults.clear();
        } else if (mx > (gui.width / 2 + ConfigurationHandler.INSTANCE.getBrowserWidth() / 2 + (ResearchCategories.researchCategories.size() > BrowserPaging.getTabPerSide() ? 24 : 2)) && my > gui.height / 2 - ConfigurationHandler.INSTANCE.getBrowserHeight() / 2 && my < gui.height / 2 + ConfigurationHandler.INSTANCE.getBrowserHeight() / 2) {
            int clicked = my - (gui.height / 2 - ConfigurationHandler.INSTANCE.getBrowserHeight() / 2 + 6);
            clicked /= 11;
            int selected = clicked + listDisplayOffset;
            if (selected < searchResults.size()) {
                ResearchItem item = ResearchCategories.getResearch(searchResults.get(selected).research);
                if (item != null) {
                    String player = gui.mc.thePlayer.getCommandSenderName();
                    if (BrowserPaging.setPageForCategory(player, item.category))
                        Utils.setActiveCategory(item.category);
                    // Node icon center is drawn at:
                    //   width / 2 - browserWidth / 2 + 27 + displayColumn * 24 - guiMapX
                    //   height / 2 - browserHeight / 2 + 28 + displayRow * 24 - guiMapY
                    // Solve for guiMapX / guiMapY to center the icon on screen.
                    // TODO if we ever implement that browser zooming feature this will most probably need to be changed
                    double mapX = item.displayColumn * 24 + 27 - ConfigurationHandler.INSTANCE.getBrowserWidth() / 2.0;
                    double mapY = item.displayRow * 24 + 28 - ConfigurationHandler.INSTANCE.getBrowserHeight() / 2.0;
                    gui.mc.displayGuiScreen(new GuiResearchRecipe(item, 0, mapX, mapY));
                }
            }
        }
    }

    /**
     * Called from {@link thaumcraft.client.gui.GuiResearchBrowser#handleMouseInput()} via
     * {@code ASMCallhook.handleMouseInput}.
     */
    public static void onMouseWheel(GuiScreen gui) {
        if (thaumSearchField == null)
            return;
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0)
            return;
        int mx = Mouse.getEventX() * gui.width / gui.mc.displayWidth;
        if (mx > (gui.width / 2 + ConfigurationHandler.INSTANCE.getBrowserWidth() / 2 + (ResearchCategories.researchCategories.size() > BrowserPaging.getTabPerSide() ? 24 : 2))) {
            if (wheel < 0)
                listDisplayOffset++;
            else
                listDisplayOffset--;
            if (listDisplayOffset > searchResults.size() - 20)
                listDisplayOffset = searchResults.size() - 20;
            if (listDisplayOffset < 0)
                listDisplayOffset = 0;
        }
    }

    @SubscribeEvent
    public void onGuiPostDraw(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (thaumSearchField != null) {
            int x = getResultDisplayAreaX(event.gui);
            int y = event.gui.height / 2 - ConfigurationHandler.INSTANCE.getBrowserHeight() / 2;
            int maxWidth = getResultDisplayAreaWidth(event.gui);

            if (!searchResults.isEmpty()) {
                UtilsFX.bindTexture("textures/misc/parchment3.png");
                GL11.glEnable(GL11.GL_BLEND);
                Tessellator tes = Tessellator.instance;
                tes.startDrawingQuads();
                tes.setColorOpaque_I(0xffffff);
                tes.addVertexWithUV(x, y + 230, 0, 0, 150 / 256f);
                tes.addVertexWithUV(x + maxWidth, y + 230, 0, 150 / 256f, 150 / 256f);
                tes.addVertexWithUV(x + maxWidth, y, 0, 150 / 256f, 0);
                tes.addVertexWithUV(x, y, 0, 0, 0);
                tes.draw();
            }
            UtilsFX.bindTexture("textures/gui/guiresearchtable2.png");
            GL11.glColor3f(1,1,1);
            event.gui.drawTexturedModalRect(thaumSearchField.xPosition - 2, thaumSearchField.yPosition - 4, 94, 8, thaumSearchField.width + 8, thaumSearchField.height);
            event.gui.drawTexturedModalRect(thaumSearchField.xPosition - 2, thaumSearchField.yPosition + thaumSearchField.height - 4, 138, 158, thaumSearchField.width + 8, 2);
            event.gui.drawTexturedModalRect(thaumSearchField.xPosition + thaumSearchField.width + 6, thaumSearchField.yPosition - 4, 244, 136, 2, thaumSearchField.height + 2);

            if (thaumSearchField.getText().isEmpty() && !thaumSearchField.isFocused())
                event.gui.drawString(event.gui.mc.fontRenderer, StatCollector.translateToLocal("tc4tweaks.gui.search"), thaumSearchField.xPosition, thaumSearchField.yPosition, 0x777777);
            else
                for (int i = 0; i < 20; i++)
                    if (i + listDisplayOffset < searchResults.size()) {
                        String name = searchResults.get(listDisplayOffset + i).display != null ? searchResults.get(listDisplayOffset + i).display : ResearchCategories.getResearch(searchResults.get(listDisplayOffset + i).research).getName();
                        name = searchResults.get(listDisplayOffset + i).modifier + event.gui.mc.fontRenderer.trimStringToWidth(name, maxWidth - 10);
                        event.gui.mc.fontRenderer.drawString(name, x + 6, y + 6 + i * 11, 0xffffff, false);
                    }

            thaumSearchField.drawTextBox();
        }
    }

    @SubscribeEvent
    public void onGuiOpen(GuiOpenEvent event) {
        if (thaumSearchField != null) {
            thaumSearchField = null;
            Keyboard.enableRepeatEvents(false);
        }
    }

    @SubscribeEvent
    public void renderTick(TickEvent.ClientTickEvent event) {
        if (thaumSearchField != null)
            if (Keyboard.isCreated() && thaumSearchField.isFocused())
                while (Keyboard.next())
                    if (Keyboard.getEventKeyState()) {
                        if (Keyboard.getEventKey() == 1)
                            Minecraft.getMinecraft().displayGuiScreen(null);
                        else {
                            thaumSearchField.textboxKeyTyped(Keyboard.getEventCharacter(), Keyboard.getEventKey());
                            listDisplayOffset = 0;
                            if (ConfigurationHandler.INSTANCE.isLimitBookSearchToCategory())
                                searchCategory = Utils.getActiveCategory();
                            buildEntryList(thaumSearchField.getText());
                        }
                    }
    }

    private static class ResearchSorter implements Comparator<SearchQuery> {
        static final ResearchSorter instance = new ResearchSorter();

        @Override
        public int compare(SearchQuery o1, SearchQuery o2) {
            String c1 = o1.display != null ? o1.display : ResearchCategories.getResearch(o1.research).getName();
            String c2 = o2.display != null ? o2.display : ResearchCategories.getResearch(o2.research).getName();
            return c1.compareToIgnoreCase(c2);
        }
    }

    private static class SearchQuery {
        public final String research;
        public final String display;
        public final String modifier;

        public SearchQuery(String research, String display) {
            this.research = research;
            this.display = display;
            modifier = display != null ? EnumChatFormatting.DARK_GRAY.toString() : "";
        }
    }
}