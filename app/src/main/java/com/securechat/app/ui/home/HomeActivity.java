package com.securechat.app.ui.home;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.securechat.app.R;
import com.securechat.app.ui.chat.ChatActivity;
import com.securechat.app.ui.common.BaseActivity;
import com.securechat.app.ui.common.ViewModelFactory;
import com.securechat.app.ui.profile.ProfileActivity;
import com.securechat.app.utils.Constants;

/**
 * Home screen — Conversation list.
 * Per spec §3.5 Screen 4:
 * - CoordinatorLayout with AppBar + RecyclerView
 * - FAB for new chat (hide on scroll down, show on scroll up)
 * - Search bar (hidden by default, slides in)
 * - Empty state when no conversations
 */
public class HomeActivity extends BaseActivity {

    private HomeViewModel viewModel;
    private ConversationAdapter adapter;
    private RecyclerView recyclerView;
    private LinearLayout emptyState;
    private LinearLayout searchBar;
    private FloatingActionButton fab;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_home);
        com.securechat.app.utils.Logger.d("HomeActivity", "onCreate() called");

        viewModel = new ViewModelProvider(this, new ViewModelFactory(this))
                .get(HomeViewModel.class);

        // Start persistent ChatService for background socket sync
        com.securechat.app.utils.Logger.d("HomeActivity", "Starting ChatService...");
        try {
            Intent serviceIntent = new Intent(this, com.securechat.app.service.ChatService.class);
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                startForegroundService(serviceIntent);
            } else {
                startService(serviceIntent);
            }
            com.securechat.app.utils.Logger.d("HomeActivity", "ChatService start request sent.");
        } catch (Exception e) {
            com.securechat.app.utils.Logger.e("HomeActivity", "Failed to start ChatService", e);
        }

        setupViews();
        setupRecyclerView();
        setupFAB();
        observeViewModel();
    }

    private void setupViews() {
        recyclerView = findViewById(R.id.conversationRecyclerView);
        emptyState = findViewById(R.id.emptyState);
        searchBar = findViewById(R.id.searchBar);
        fab = findViewById(R.id.fabNewChat);

        // Search toggle
        findViewById(R.id.searchButton).setOnClickListener(v -> toggleSearchBar());
        findViewById(R.id.closeSearchButton).setOnClickListener(v -> toggleSearchBar());

        // Profile button
        findViewById(R.id.profileButton).setOnClickListener(v -> {
            startActivity(new Intent(this, ProfileActivity.class));
        });

        // Search input listener
        EditText searchInput = findViewById(R.id.searchInput);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                viewModel.searchConversations(s.toString());
            }
        });
    }

    private void setupRecyclerView() {
        adapter = new ConversationAdapter();
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        recyclerView.setAdapter(adapter);

        adapter.setOnConversationClickListener(conversation -> {
            Intent intent = new Intent(this, ChatActivity.class);
            intent.putExtra(Constants.EXTRA_CONVERSATION_ID, conversation.getId());
            intent.putExtra(Constants.EXTRA_USER_ID, conversation.getParticipantId());
            intent.putExtra(Constants.EXTRA_DISPLAY_NAME, conversation.getParticipantName());
            startActivity(intent);
            overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
        });
    }

    private void setupFAB() {
        // Hide FAB on scroll down, show on scroll up
        recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(RecyclerView rv, int dx, int dy) {
                if (dy > 0 && fab.isShown()) {
                    fab.hide();
                } else if (dy < 0 && !fab.isShown()) {
                    fab.show();
                }
            }
        });

        fab.setOnClickListener(v -> showStartChatDialog());
    }

    private void showStartChatDialog() {
        android.widget.EditText input = new android.widget.EditText(this);
        input.setHint("Enter username");
        input.setSingleLine(true);
        
        // Add margins/padding to EditText
        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        android.widget.FrameLayout.LayoutParams params = new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
        params.leftMargin = getResources().getDimensionPixelSize(R.dimen.space_24);
        params.rightMargin = getResources().getDimensionPixelSize(R.dimen.space_24);
        params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_12);
        params.bottomMargin = getResources().getDimensionPixelSize(R.dimen.space_12);
        input.setLayoutParams(params);
        container.addView(input);

        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle("New Chat")
                .setMessage("Enter the username of the person you want to chat with:")
                .setView(container)
                .setPositiveButton("Start", (dialog, which) -> {
                    String targetUsername = input.getText().toString().trim();
                    if (!targetUsername.isEmpty()) {
                        startChatWithUser(targetUsername);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startChatWithUser(String targetUsername) {
        String currentUsername = com.securechat.app.crypto.KeyStoreManager.getString(
                com.securechat.app.crypto.KeyStoreManager.KEY_USERNAME, "");
        if (targetUsername.equalsIgnoreCase(currentUsername)) {
            android.widget.Toast.makeText(this, "You cannot chat with yourself", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }

        // Show a progress indicator
        com.google.android.material.dialog.MaterialAlertDialogBuilder progressDialogBuilder = 
                new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle("Searching...")
                        .setMessage("Looking up user public keys...")
                        .setCancelable(false);
        androidx.appcompat.app.AlertDialog progressDialog = progressDialogBuilder.show();

        // Send public key request to the server
        String jwt = com.securechat.app.crypto.KeyStoreManager.getString(
                com.securechat.app.crypto.KeyStoreManager.KEY_JWT_TOKEN, null);
        if (jwt != null && com.securechat.app.service.ChatService.getInstance() != null) {
            String req = com.securechat.app.network.MessageProtocol.createKeyRequest(targetUsername, jwt);
            com.securechat.app.service.ChatService.getInstance().sendMessage(req);
        }

        // Observe the database for this user to be created or updated with a key
        androidx.lifecycle.LiveData<com.securechat.app.data.model.User> userLive = 
                viewModel.getUserByUsernameLive(targetUsername);
        
        // Timeout handler
        android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        Runnable timeoutRunnable = () -> {
            userLive.removeObservers(this);
            progressDialog.dismiss();
            android.widget.Toast.makeText(this, "User lookup timed out or not found", android.widget.Toast.LENGTH_SHORT).show();
        };
        handler.postDelayed(timeoutRunnable, 6000); // 6 second timeout

        userLive.observe(this, new androidx.lifecycle.Observer<com.securechat.app.data.model.User>() {
            @Override
            public void onChanged(com.securechat.app.data.model.User user) {
                if (user != null && user.getRsaPublicKey() != null) {
                    // Stop observation and cancel timeout
                    userLive.removeObserver(this);
                    handler.removeCallbacks(timeoutRunnable);
                    progressDialog.dismiss();

                    // Start chat activity
                    String currentUserId = com.securechat.app.crypto.KeyStoreManager.getString(
                            com.securechat.app.crypto.KeyStoreManager.KEY_USER_ID, "");
                    String conversationId = com.securechat.app.data.model.Conversation.generateId(currentUserId, user.getId());

                    Intent intent = new Intent(HomeActivity.this, ChatActivity.class);
                    intent.putExtra(Constants.EXTRA_CONVERSATION_ID, conversationId);
                    intent.putExtra(Constants.EXTRA_USER_ID, user.getId());
                    intent.putExtra(Constants.EXTRA_DISPLAY_NAME, user.getDisplayName());
                    startActivity(intent);
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                }
            }
        });
    }

    private void observeViewModel() {
        viewModel.getConversationsLiveData().observe(this, conversations -> {
            if (conversations == null || conversations.isEmpty()) {
                recyclerView.setVisibility(View.GONE);
                emptyState.setVisibility(View.VISIBLE);
            } else {
                recyclerView.setVisibility(View.VISIBLE);
                emptyState.setVisibility(View.GONE);
                adapter.submitList(conversations);
            }
        });
    }

    private void toggleSearchBar() {
        if (searchBar.getVisibility() == View.VISIBLE) {
            searchBar.setVisibility(View.GONE);
        } else {
            searchBar.setVisibility(View.VISIBLE);
            EditText searchInput = findViewById(R.id.searchInput);
            searchInput.requestFocus();
        }
    }
}
