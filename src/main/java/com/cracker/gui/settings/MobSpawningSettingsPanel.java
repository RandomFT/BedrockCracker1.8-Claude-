package com.cracker.gui.settings;

import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ImageIcon;
import javax.swing.JCheckBox;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.cracker.exception.AppException;
import com.cracker.gui.components.IconTitledBorder;
import com.cracker.gui.components.InfoLabel;
import com.cracker.gui.components.NumberField;
import com.cracker.minecraft.BlockPos;
import com.cracker.minecraft.ChunkPos;
import com.cracker.minecraft.MobType;
import com.cracker.settings.MobSpawningSettings;
import com.cracker.translation.ErrorKey;
import com.cracker.translation.MessageKey;
import com.cracker.translation.OperationKey;
import com.cracker.translation.Translations;
import com.formdev.flatlaf.FlatClientProperties;

@SuppressWarnings("serial")
public class MobSpawningSettingsPanel extends JPanel {
	
	private static final int DYNAMIC_ROWS = 0;
	private static final int GRID_COLUMNS = 1;
	
	private static final int GAP_X = 10;
	private static final int GAP_Y = 10;
	
	private static final int PADDING = 10;
	
	private static final ImageIcon MOB_SPAWNING_ICON = new ImageIcon(MobSpawningSettingsPanel.class.getResource("/images/egg_icon.png"));
	
	private final IconTitledBorder titledBorder = new IconTitledBorder(MOB_SPAWNING_ICON);
	private final InfoLabel mobSwitchesLabel = new InfoLabel();
	private final InfoLabel controlChunkLabel = new InfoLabel();
	
	private final JCheckBox[] mobSwitchChecks = new JCheckBox[] {
    		new JCheckBox(), 
    		new JCheckBox(), 
    		new JCheckBox(), 
    		new JCheckBox()};
	private final JTextField controlChunkXField = new NumberField(4);
	private final JTextField controlChunkZField = new NumberField(4);
	
	// 1.8: position of the player and, optionally, of the world spawn
	private final InfoLabel playerPosLabel = new InfoLabel();
	private final InfoLabel worldSpawnLabel = new InfoLabel();
	private final JTextField[] playerPosFields = {new NumberField(6, true), new NumberField(4, true), new NumberField(6, true)};
	private final JTextField[] worldSpawnFields = {new NumberField(4), new NumberField(4), new NumberField(4)};
	
	public MobSpawningSettingsPanel() {

        setLayout(new GridLayout(DYNAMIC_ROWS, GRID_COLUMNS, GAP_X, GAP_Y));
        
        setBorder(BorderFactory.createCompoundBorder(titledBorder, BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING)));
    	
        add(new MobSwitchEntryPanel());
        add(new ControlChunkPosEntryPanel());
	}
	
	private class MobSwitchEntryPanel extends JPanel {
		
		private MobSwitchEntryPanel() {
			
			initMobSwitchChecks();
		
	        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));

	        add(mobSwitchesLabel);
	        add(Box.createVerticalStrut(5));
	        
	        JPanel switchesPanel = new JPanel();
	        switchesPanel.setLayout(new BoxLayout(switchesPanel, BoxLayout.Y_AXIS));
	        switchesPanel.setAlignmentX(JPanel.CENTER_ALIGNMENT);

	        for (JCheckBox mobSwitchCheck : mobSwitchChecks) {
	            mobSwitchCheck.setSelected(true);
	            switchesPanel.add(mobSwitchCheck);
	        }

	        add(switchesPanel);  
	        
	        add(Box.createVerticalStrut(5)); //maybe move up one level TODO and maybe delete obviously
	        
	        refreshPlaceholders();
		}
		
		private void initMobSwitchChecks() {
			
	        for (JCheckBox mobSwitchCheck : mobSwitchChecks) {
	            
	            mobSwitchCheck.addActionListener(e -> {
	            	refreshPlaceholders();
	            });
	        }
		}
	}
	
	private class ControlChunkPosEntryPanel extends JPanel {
		
		private ControlChunkPosEntryPanel() {
			
	    	setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	    	
	        JPanel controlChunkRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
	        controlChunkRow.add(controlChunkXField);
	        controlChunkRow.add(controlChunkZField);

	    	add(controlChunkLabel);
	    	add(Box.createVerticalStrut(5));
	        add(controlChunkRow);
	        
	        // Same grid cell, so the rows keep their natural height
	        add(Box.createVerticalStrut(5));
	        add(new PositionEntryPanel(playerPosLabel, playerPosFields));
	        add(Box.createVerticalStrut(5));
	        add(new PositionEntryPanel(worldSpawnLabel, worldSpawnFields));
		}
	}
	
	private class PositionEntryPanel extends JPanel {
		
		private PositionEntryPanel(InfoLabel label, JTextField[] fields) {
			
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
			
			JPanel row = new JPanel(new FlowLayout(FlowLayout.CENTER, 5, 0));
			for (JTextField field : fields) row.add(field);
			
			add(label);
			add(Box.createVerticalStrut(5));
			add(row);
		}
	}
	
	/* The three coordinates of a row, or null if the row is empty. */
	private static double[] parsePosition(JTextField[] fields) {
		
		if (fields[0].getText().isBlank() && fields[1].getText().isBlank() && fields[2].getText().isBlank()) return null;
		
		double[] position = new double[3];
		for (int i = 0; i < 3; i++) position[i] = Double.parseDouble(fields[i].getText().trim().replace(',', '.'));
		return position;
	}
	
	/* The control chunk as typed, or null if it is missing or not a number. */
	public ChunkPos typedControlChunk() {
		try {
			return new ChunkPos(Integer.parseInt(controlChunkXField.getText().trim()),
					Integer.parseInt(controlChunkZField.getText().trim()));
		} catch (NumberFormatException e) {
			return null;
		}
	}
	
	public MobSpawningSettings parseSettings() throws AppException {
		try {
			boolean mobSpawning = !(
					mobSwitchChecks[0].isSelected() && 
					mobSwitchChecks[1].isSelected() && 
					mobSwitchChecks[2].isSelected() && 
					mobSwitchChecks[3].isSelected());
	    			
			Map<MobType,Boolean> switches = Map.of(
					MobType.HOSTILE, mobSwitchChecks[0].isSelected(),
					MobType.PASSIVE, mobSwitchChecks[1].isSelected(),
					MobType.AMBIENT, mobSwitchChecks[2].isSelected(),
					MobType.WATER, mobSwitchChecks[3].isSelected()         
			);
			
			int controlChunkX = !mobSpawning ? 0 : Integer.parseInt(controlChunkXField.getText().trim());
			int controlChunkZ = !mobSpawning ? 0 : Integer.parseInt(controlChunkZField.getText().trim());
			
			ChunkPos controlChunk = new ChunkPos(controlChunkX, controlChunkZ);
			
			double[] playerPos = !mobSpawning ? null : parsePosition(playerPosFields);
			double[] spawn = !mobSpawning ? null : parsePosition(worldSpawnFields);
			
			BlockPos worldSpawn = spawn == null ? null : new BlockPos((int) spawn[0], (int) spawn[1], (int) spawn[2]);
	    	
	    	return new MobSpawningSettings(
	    			mobSpawning,
	    			switches,
	    			controlChunk,
	    			playerPos,
	    			worldSpawn);
	    	
	    } catch (NumberFormatException e) {
	    	throw new AppException(
	    			OperationKey.PARSE_GUI,
	    			ErrorKey.INVALID_NUMBER_FORMAT,
	    			e
	    		);
	    }
	}
	
	public void loadSettings(MobSpawningSettings mobSpawningSettings) {
		
		mobSwitchChecks[0].setSelected(mobSpawningSettings.switches().get(MobType.HOSTILE));
		mobSwitchChecks[1].setSelected(mobSpawningSettings.switches().get(MobType.PASSIVE));
		mobSwitchChecks[2].setSelected(mobSpawningSettings.switches().get(MobType.AMBIENT));
		mobSwitchChecks[3].setSelected(mobSpawningSettings.switches().get(MobType.WATER));
		
		controlChunkXField.setText(mobSpawningSettings.mobSpawning() ? String.valueOf(mobSpawningSettings.controlChunkPos().getX()) : "");
		controlChunkZField.setText(mobSpawningSettings.mobSpawning() ? String.valueOf(mobSpawningSettings.controlChunkPos().getZ()) : "");
		
		
		double[] playerPos = mobSpawningSettings.playerPos();
		for (int i = 0; i < 3; i++) playerPosFields[i].setText(playerPos == null ? "" : String.valueOf(playerPos[i]));
		
		BlockPos spawn = mobSpawningSettings.worldSpawn();
		int[] values = spawn == null ? null : new int[] {spawn.x, spawn.y, spawn.z};
		for (int i = 0; i < 3; i++) worldSpawnFields[i].setText(values == null ? "" : String.valueOf(values[i]));
		
		refreshPlaceholders();
	}
	
	public void clearSettings() {
		
	    mobSwitchChecks[0].setSelected(true);
	    mobSwitchChecks[1].setSelected(true);
	    mobSwitchChecks[2].setSelected(true);
	    mobSwitchChecks[3].setSelected(true);

	    controlChunkXField.setText("");
	    controlChunkZField.setText("");
	    
	    for (JTextField field : playerPosFields) field.setText("");
	    for (JTextField field : worldSpawnFields) field.setText("");
	}
	
	public void refreshPlaceholders() {
    	
        boolean mobSpawning = !(
                mobSwitchChecks[0].isSelected() &&
                mobSwitchChecks[1].isSelected() &&
                mobSwitchChecks[2].isSelected() &&
                mobSwitchChecks[3].isSelected());
        
        controlChunkXField.setEnabled(mobSpawning);
        controlChunkZField.setEnabled(mobSpawning);
        
        controlChunkXField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, !mobSpawning ? "-" : "X");
        controlChunkZField.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, !mobSpawning ? "-" : "Z");
        
        String[] axes = {"X", "Y", "Z"};
        for (int i = 0; i < 3; i++) {
        	for (JTextField field : new JTextField[] {playerPosFields[i], worldSpawnFields[i]}) {
        		field.setEnabled(mobSpawning);
        		field.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, !mobSpawning ? "-" : axes[i]);
        	}
        }
	}
	
	public void setDevMode(Boolean dev) {
		mobSwitchChecks[1].setEnabled(dev);
		if (!dev) mobSwitchChecks[1].setSelected(true);
	}
	
	public void updateTranslations() {
    	titledBorder.setTitle(Translations.INSTANCE.get(MessageKey.MOB_SPAWNING));
    	
    	mobSwitchesLabel.setText(Translations.INSTANCE.get(MessageKey.MOB_SWITCHES));
    	//mobSwitchesLabel.setToolTipIcon(new ImageIcon(getClass().getResource("/images/tile_dark.png")));
    	mobSwitchesLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.MOB_SWITCHES));
    	mobSwitchesLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.MOB_SWITCHES.tooltipKey()));
    	
    	controlChunkLabel.setText(Translations.INSTANCE.get(MessageKey.CONTROL_CHUNK));
    	//controlChunkLabel.setToolTipIcon(new ImageIcon(getClass().getResource("/images/tile_dark.png")));
    	controlChunkLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.CONTROL_CHUNK));
    	controlChunkLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.CONTROL_CHUNK.tooltipKey()));
    	
    	for (var entry : Map.of(playerPosLabel, MessageKey.PLAYER_POSITION, worldSpawnLabel, MessageKey.WORLD_SPAWN).entrySet()) {
    		entry.getKey().setText(Translations.INSTANCE.get(entry.getValue()));
    		entry.getKey().setToolTipTitle(Translations.INSTANCE.get(entry.getValue()));
    		entry.getKey().setToolTipDescription(Translations.INSTANCE.get(entry.getValue().tooltipKey()));
    	}
    	
        mobSwitchChecks[0].setText(Translations.INSTANCE.get(MessageKey.HOSTILE));
        mobSwitchChecks[1].setText(Translations.INSTANCE.get(MessageKey.PASSIVE));
        mobSwitchChecks[2].setText(Translations.INSTANCE.get(MessageKey.AMBIENT));
        mobSwitchChecks[3].setText(Translations.INSTANCE.get(MessageKey.WATER));
	}
}
