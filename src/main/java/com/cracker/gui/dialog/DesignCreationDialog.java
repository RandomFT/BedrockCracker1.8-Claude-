package com.cracker.gui.dialog;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FileDialog;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.KeyboardFocusManager;
import java.awt.Window;
import java.io.File;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSeparator;
import javax.swing.JTextField;

import com.cracker.design.Design;
import com.cracker.design.DesignBuilder;
import com.cracker.design.DesignStorage;
import com.cracker.exception.AppException;
import com.cracker.exception.ExceptionHandler;
import com.cracker.minecraft.Minecraft;
import com.cracker.minecraft.MinecraftVersion;
import com.cracker.schematic.Schematic;
import com.cracker.schematic.Schematic.SchematicData;
import com.cracker.schematic.WorldReader;
import com.cracker.translation.ErrorKey;
import com.cracker.translation.MessageKey;
import com.cracker.translation.OperationKey;
import com.cracker.translation.Translations;
import com.cracker.gui.components.NumberField;
import com.cracker.gui.components.SchematicRender;
import com.cracker.gui.AppWindow;
import com.cracker.gui.components.InfoLabel;

@SuppressWarnings("serial")
public class DesignCreationDialog extends JPanel {
	
	private final InfoLabel nameLabel = new InfoLabel();
	private final InfoLabel compatibilityLabel = new InfoLabel();
	private final InfoLabel defaultDelayLabel = new InfoLabel();
	private final InfoLabel instantLineCallsLabel = new InfoLabel();
	
	private JTextField nameField;
	private EnumMap<MinecraftVersion, JCheckBox> versionChecks;
	private JTextField defaultDelayField;
	private JTextField instantLineField;
	
	private JButton saveButton = new JButton();
	private JButton schematicButton = new JButton();
	private JButton worldButton = new JButton();
	
	private final SchematicRender schematicViewer = new SchematicRender();
	private SchematicData schematicData;
	
	private final DesignBuilder designBuilder = new DesignBuilder();
	
	public DesignCreationDialog() {
    	
    	final int PADDING = 10;
    	
    	setLayout(new BorderLayout());
        setBorder(BorderFactory.createEmptyBorder(PADDING, PADDING, PADDING, PADDING));
    	
    	JPanel designGrid = new JPanel(new GridBagLayout());
    	
    	schematicViewer.setMinimumSize(new Dimension(350, 350));
    	schematicViewer.setPreferredSize(new Dimension(350, 350));

    	GridBagConstraints gbc = new GridBagConstraints();
    	gbc.gridy = 0;
    	gbc.insets = new Insets(0, PADDING, 0, PADDING);
    	
    	gbc.gridx = 0;
    	gbc.weightx = 1.0;
    	gbc.weighty = 1.0;
    	gbc.fill = GridBagConstraints.BOTH;
    	designGrid.add(schematicViewer, gbc);
    	
    	gbc.gridx = 1;
    	gbc.weightx = 0.0;
    	gbc.weighty = 1.0;
    	gbc.fill = GridBagConstraints.BOTH;
    	designGrid.add(new MetadataPanel(), gbc);
    	
        add(designGrid);
        add(new ButtonPanel(), BorderLayout.SOUTH);
	}
	
	private class MetadataPanel extends JPanel {
		
		private MetadataPanel() {
		
			setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	    	
	    	add(new NameEntryPanel());
	    	add(new CompatibilityEntryPanel());
	    	add(new DefaultDelayEntryPanel());
	    	add(new InstantLineCallsEntryPanel());
	    	
	    	updateTranslations();
		}
	}
	
	private class NameEntryPanel extends JPanel {
		
		private NameEntryPanel() {
		
	    	setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	    	
	    	add(nameLabel);
	    	add(Box.createVerticalStrut(3));
	        nameField = new JTextField(5);
	        Dimension pref = nameField.getPreferredSize();
	        nameField.setMaximumSize(new Dimension(pref.width*3, pref.height*4));
	        add(nameField);
	        add(Box.createVerticalStrut(3));
		}
	}
	
	private class CompatibilityEntryPanel extends JPanel {
		
	    private CompatibilityEntryPanel() {
	    	
	        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	        
	        add(compatibilityLabel);
	        add(Box.createVerticalStrut(5));
	        
	        JPanel versionsPanel = new JPanel();
	        versionsPanel.setLayout(new BoxLayout(versionsPanel, BoxLayout.Y_AXIS));
	        versionsPanel.setAlignmentX(JPanel.CENTER_ALIGNMENT);
	        
	        versionChecks = new EnumMap<>(MinecraftVersion.class);
	        
			for (MinecraftVersion version : Minecraft.AVAILABLE_VERSION_LIST) {
				
				JCheckBox versionCheck = new JCheckBox(version.toString());
				versionsPanel.add(versionCheck);
			    versionChecks.put(version, versionCheck);
			}
			
			add(versionsPanel);
	        
	        add(Box.createVerticalStrut(5));
	    }
    }
	
	private class DefaultDelayEntryPanel extends JPanel {
	
	    private DefaultDelayEntryPanel() {
	    	
	    	setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	    	
	    	add(defaultDelayLabel);
	    	add(Box.createVerticalStrut(3));
	        defaultDelayField = new NumberField(5);
	        add(defaultDelayField);
	        add(Box.createVerticalStrut(3));
	    }
    }
	
	private class InstantLineCallsEntryPanel extends JPanel {

		private InstantLineCallsEntryPanel() {
			
	    	setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
	    	
	    	add(instantLineCallsLabel);
	    	add(Box.createVerticalStrut(3));
	        instantLineField = new NumberField(5);
	        add(instantLineField);
	        add(Box.createVerticalStrut(3));
		}
	}
	
	private class ButtonPanel extends JPanel {
    	
    	private ButtonPanel() {

    		setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        	
            JPanel bottomPanel = new JPanel(new BorderLayout());
            
            JPanel buttonPanel = new JPanel();
            
            //schematicButton.setToolTipText("If you have selected a custom design, please provide a 15x15 chunk .schematic file of your setup."); //TODO
            
            schematicButton.addActionListener(e -> loadSchematic());
            
            saveButton.setEnabled(false);
            
            saveButton.addActionListener(e -> generateJson());
            
            worldButton.addActionListener(e -> loadWorld());
            
            buttonPanel.add(worldButton);
            buttonPanel.add(schematicButton);
            buttonPanel.add(saveButton);
            
            bottomPanel.add(buttonPanel, BorderLayout.EAST);
            
            add(Box.createVerticalStrut(5));
            add(new JSeparator());
            add(Box.createVerticalStrut(10));
            
            add(bottomPanel);
    	}
    }
	
	private void loadSchematic() {
		try {
	    	FileDialog schematicDialog = null;
	    	
	        schematicDialog = new FileDialog(schematicDialog, Translations.INSTANCE.get(OperationKey.READ_SCHEMATIC), FileDialog.LOAD);
	        schematicDialog.setFilenameFilter((dir, name) -> name.toLowerCase().endsWith(".schematic"));
	        schematicDialog.setVisible(true);
	        
	        String fileName = schematicDialog.getFile();
	        String dirName = schematicDialog.getDirectory();
	        
	        if (fileName == null || dirName == null) throw new AppException(
	        		OperationKey.READ_SCHEMATIC,
	        		ErrorKey.FILE_NOT_FOUND,
	        		fileName,
	        		dirName
	        	);
	        	
            File schematicFile = new File(dirName, fileName);
            
        	schematicData = Schematic.load(schematicFile);
			schematicViewer.loadSchematic(schematicData);
			saveButton.setEnabled(true);
				
        } catch (AppException e) {
        	saveButton.setEnabled(false);
        	ExceptionHandler.handle(e);
        }
    }
	
	/* Reads the area around the control chunk from a saved world instead of a schematic. */
	private void loadWorld() {
		
		JFileChooser chooser = new JFileChooser(savesDirectory());
		chooser.setDialogTitle(Translations.INSTANCE.get(OperationKey.READ_WORLD));
		chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
		
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
		
		NumberField chunkX = new NumberField(5);
		NumberField chunkZ = new NumberField(5);
		
		JPanel chunkPanel = new JPanel();
		chunkPanel.add(new JLabel(Translations.INSTANCE.get(MessageKey.CONTROL_CHUNK)));
		chunkPanel.add(chunkX);
		chunkPanel.add(chunkZ);
		
		if (JOptionPane.showConfirmDialog(this, chunkPanel, Translations.INSTANCE.get(OperationKey.READ_WORLD),
				JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
		
		try {
			schematicData = WorldReader.load(chooser.getSelectedFile(),
					Integer.parseInt(chunkX.getText().trim()), Integer.parseInt(chunkZ.getText().trim()));
			schematicViewer.loadSchematic(schematicData);
			saveButton.setEnabled(true);
			
		} catch (NumberFormatException e) {
			saveButton.setEnabled(false);
			ExceptionHandler.handle(new AppException(OperationKey.PARSE_GUI, ErrorKey.INVALID_NUMBER_FORMAT, e));
			
		} catch (AppException e) {
			saveButton.setEnabled(false);
			ExceptionHandler.handle(e);
		}
	}
	
	/* The singleplayer saves folder, if it is in the usual place. */
	private static File savesDirectory() {
		
		String appData = System.getenv("APPDATA");
		File saves = new File(appData != null ? appData : System.getProperty("user.home"),
				".minecraft" + File.separator + "saves");
		
		return saves.isDirectory() ? saves : null;
	}
	
	private void generateJson() {
		try {
			String designName = nameField.getText();
			
			List<MinecraftVersion> compatibleVersions = new ArrayList<>();
			
			for (var versionCheckEntry : versionChecks.entrySet()) {
				
			    if (versionCheckEntry.getValue().isSelected()) compatibleVersions.add(versionCheckEntry.getKey());
			}
			
			int defaultDelay = Integer.parseInt(defaultDelayField.getText()); 
			int instantLineCalls = Integer.parseInt(instantLineField.getText());
	        
			Design design = designBuilder.build(designName, compatibleVersions, defaultDelay, instantLineCalls, schematicData);
			
			DesignStorage.INSTANCE.save(design);
		    
		} catch (AppException e) {
			ExceptionHandler.handle(e);
		}
	}
	
	public static void display() {

		Window owner = KeyboardFocusManager.getCurrentKeyboardFocusManager().getActiveWindow();
		
		JDialog dialog = new JDialog(
			owner,
			Translations.INSTANCE.get(OperationKey.SAVE_DESIGN),
			JDialog.ModalityType.APPLICATION_MODAL
		);

		dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
		dialog.setResizable(false);

		DesignCreationDialog panel = new DesignCreationDialog();

		dialog.setContentPane(panel);
		dialog.pack();
		dialog.setLocationRelativeTo(owner);
		dialog.setVisible(true);
	}
	
	public void updateTranslations() {
		
		nameLabel.setText(Translations.INSTANCE.get(MessageKey.DESIGN_NAME));
		nameLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.DESIGN_NAME));
		nameLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.DESIGN_NAME.tooltipKey()));
		
		compatibilityLabel.setText(Translations.INSTANCE.get(MessageKey.COMPATIBLE_VERSIONS));
		compatibilityLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.COMPATIBLE_VERSIONS));
		compatibilityLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.COMPATIBLE_VERSIONS.tooltipKey()));
		
		defaultDelayLabel.setText(Translations.INSTANCE.get(MessageKey.REFERENTIAL_DEFAULT_DELAY));
		defaultDelayLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.REFERENTIAL_DEFAULT_DELAY));
		defaultDelayLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.REFERENTIAL_DEFAULT_DELAY.tooltipKey()));
		
		instantLineCallsLabel.setText(Translations.INSTANCE.get(MessageKey.REFERENTIAL_INSTANT_LINE_CALLS));
		instantLineCallsLabel.setToolTipTitle(Translations.INSTANCE.get(MessageKey.REFERENTIAL_INSTANT_LINE_CALLS));
		instantLineCallsLabel.setToolTipDescription(Translations.INSTANCE.get(MessageKey.REFERENTIAL_INSTANT_LINE_CALLS.tooltipKey()));
		
		saveButton.setText(Translations.INSTANCE.get(MessageKey.SAVE));
		schematicButton.setText(Translations.INSTANCE.get(MessageKey.SCHEMATIC));
		worldButton.setText(Translations.INSTANCE.get(MessageKey.WORLD));
		worldButton.setToolTipText(Translations.INSTANCE.get(MessageKey.WORLD.tooltipKey()));
		
		nameLabel.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		compatibilityLabel.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		defaultDelayLabel.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		instantLineCallsLabel.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		
		for (var versionCheckEntry : versionChecks.entrySet()) versionCheckEntry.getValue().setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		
		saveButton.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		schematicButton.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
		worldButton.setFont(AppWindow.MINECRAFT_FONT.deriveFont(AppWindow.BASE_FONT_SIZE));
	}
}
